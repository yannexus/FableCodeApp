package com.fablecode.terminal.pty;

import java.io.IOException;
import java.lang.foreign.AddressLayout;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Windows ConPTY 后端（Java 25 FFM 直接调用 kernel32）。
 *
 * <p>用 {@code CreatePseudoConsole} 创建伪终端，用 {@code CreateProcessW} +
 * {@code PROC_THREAD_ATTRIBUTE_PSEUDOCONSOLE} 把子进程挂到伪终端上；子进程树用
 * Job Object（KILL_ON_JOB_CLOSE）托管，关闭会话时整棵树一起回收。</p>
 */
final class WindowsConPty {

  /** 伪终端输入 / 输出管道大小。 */
  private static final int PIPE_BUFFER_SIZE = 64 * 1024;

  /** 单次阻塞读取的最大字节数。 */
  private static final int READ_BUFFER_SIZE = 16 * 1024;

  /** PROC_THREAD_ATTRIBUTE_PSEUDOCONSOLE = PROC_THREAD_ATTRIBUTE_NUMBER + 22。 */
  private static final long PROC_THREAD_ATTRIBUTE_PSEUDOCONSOLE = 0x0002_0016L;

  /** STARTUPINFOEXW 在 64 位 Windows 上的大小。 */
  private static final long STARTUPINFOEXW_SIZE = 112;

  /** STARTUPINFOEXW.lpAttributeList 在 64 位 Windows 上的偏移。 */
  private static final long STARTUPINFOEXW_ATTR_LIST_OFFSET = 104;

  /** STARTUPINFOEXW.dwFlags 在 64 位 Windows 上的偏移。 */
  private static final long STARTUPINFOEXW_DW_FLAGS_OFFSET = 60;

  /** STARTF_USESTDHANDLES：显式使用 STARTUPINFO 里的标准句柄字段（这里全为 NULL）。 */
  private static final int STARTF_USESTDHANDLES = 0x0000_0100;

  /** EXTENDED_STARTUPINFO_PRESENT：CreateProcessW 使用 STARTUPINFOEXW。 */
  private static final int EXTENDED_STARTUPINFO_PRESENT = 0x0008_0000;

  /** CREATE_UNICODE_ENVIRONMENT：lpEnvironment 为 UTF-16 环境块。 */
  private static final int CREATE_UNICODE_ENVIRONMENT = 0x0000_0400;

  /** JOBOBJECT_EXTENDED_LIMIT_INFORMATION 中 LimitFlags 的偏移。 */
  private static final long JOB_BASIC_LIMIT_FLAGS_OFFSET = 16;

  /** JOBOBJECT_EXTENDED_LIMIT_INFORMATION 在 64 位 Windows 上的大小。 */
  private static final long JOB_EXTENDED_LIMIT_INFO_SIZE = 144;

  /** JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE。 */
  private static final int JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE = 0x0000_2000;

  /** JobObjectExtendedLimitInformation。 */
  private static final int JOB_OBJECT_EXTENDED_LIMIT_INFORMATION_CLASS = 9;

  /** WaitForSingleObject：对象已触发。 */
  private static final int WAIT_OBJECT_0 = 0;

  /** WaitForSingleObject：超时仍存活。 */
  private static final int WAIT_TIMEOUT = 258;

  /** 常见管道关闭 / 取消错误码。 */
  private static final int ERROR_BROKEN_PIPE = 109;
  private static final int ERROR_NO_DATA = 232;
  private static final int ERROR_OPERATION_ABORTED = 995;

  private static final ValueLayout.OfInt DWORD = ValueLayout.JAVA_INT;
  private static final ValueLayout.OfLong SIZE_T = ValueLayout.JAVA_LONG;
  private static final AddressLayout HANDLE = ValueLayout.ADDRESS;

  private WindowsConPty() {
  }

  /**
   * 当前 Windows 是否提供 ConPTY API。
   *
   * @return true 表示可以创建伪终端
   */
  static boolean isSupported() {
    String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
    if (!os.contains("win")) {
      return false;
    }
    try {
      NativeApi.get();
      return true;
    } catch (Throwable ignored) {
      return false;
    }
  }

  /**
   * 打开 Windows ConPTY 会话。
   *
   * @param spec 启动参数
   * @return PTY 会话
   * @throws IOException 任一原生步骤失败
   */
  static PtySession open(PtySpec spec) throws IOException {
    NativeApi api;
    try {
      api = NativeApi.get();
    } catch (Throwable error) {
      throw new IOException("当前系统不支持 Windows ConPTY", error);
    }

    // 启动阶段的原生内存（命令行、环境块、属性列表）在 CreateProcessW 返回后即可释放。
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment inReadPtr = arena.allocate(HANDLE);
      MemorySegment inWritePtr = arena.allocate(HANDLE);
      MemorySegment outReadPtr = arena.allocate(HANDLE);
      MemorySegment outWritePtr = arena.allocate(HANDLE);

      if (!api.createPipe(inReadPtr, inWritePtr)) {
        throw api.error("CreatePipe(input)");
      }
      long hInRead = handleOf(inReadPtr);
      long hInWrite = handleOf(inWritePtr);
      if (!api.createPipe(outReadPtr, outWritePtr)) {
        api.closeHandle(hInRead);
        api.closeHandle(hInWrite);
        throw api.error("CreatePipe(output)");
      }
      long hOutRead = handleOf(outReadPtr);
      long hOutWrite = handleOf(outWritePtr);

      MemorySegment hpcPtr = arena.allocate(HANDLE);
      int hr = api.createPseudoConsole(
          packCoord(spec.size().cols(), spec.size().rows()),
          MemorySegment.ofAddress(hInRead), MemorySegment.ofAddress(hOutWrite),
          0, hpcPtr);
      if (hr < 0) {
        api.closeHandle(hInRead);
        api.closeHandle(hInWrite);
        api.closeHandle(hOutRead);
        api.closeHandle(hOutWrite);
        throw new IOException("CreatePseudoConsole 失败：HRESULT=0x" + Integer.toHexString(hr));
      }
      long hpc = handleOf(hpcPtr);

      long processHandle = 0;
      long threadHandle = 0;
      long jobHandle = 0;
      boolean attrInitialized = false;
      MemorySegment attrList = MemorySegment.NULL;
      try {
        // 1) 属性列表：先查询所需大小，再初始化并挂上伪终端句柄。
        MemorySegment attrSizePtr = arena.allocate(SIZE_T);
        api.initializeProcThreadAttributeList(MemorySegment.NULL, 1, 0, attrSizePtr);
        long attrSize = attrSizePtr.get(SIZE_T, 0);
        if (attrSize <= 0) {
          throw new IOException("InitializeProcThreadAttributeList 未返回属性列表大小");
        }
        attrList = arena.allocate(attrSize, 16);
        if (!api.initializeProcThreadAttributeList(attrList, 1, 0, attrSizePtr)) {
          throw api.error("InitializeProcThreadAttributeList");
        }
        attrInitialized = true;
        if (!api.updateProcThreadAttribute(attrList, 0,
            PROC_THREAD_ATTRIBUTE_PSEUDOCONSOLE, MemorySegment.ofAddress(hpc), 8L)) {
          throw api.error("UpdateProcThreadAttribute(PSEUDOCONSOLE)");
        }

        // 2) STARTUPINFOEXW：显式清零后写 cb、dwFlags 与 lpAttributeList。
        MemorySegment startupInfo = arena.allocate(STARTUPINFOEXW_SIZE);
        startupInfo.fill((byte) 0);
        startupInfo.set(DWORD, 0, (int) STARTUPINFOEXW_SIZE);
        // 关键：父进程的标准流可能被重定向到管道 / NUL（IDE、Surefire 等）。
        // 置 STARTF_USESTDHANDLES 且三个句柄保持 NULL，避免子进程继承父进程标准流，
        // 从而让 ConPTY 接管子进程的 stdin/stdout/stderr。
        startupInfo.set(DWORD, STARTUPINFOEXW_DW_FLAGS_OFFSET, STARTF_USESTDHANDLES);
        startupInfo.set(HANDLE, STARTUPINFOEXW_ATTR_LIST_OFFSET,
            MemorySegment.ofAddress(attrList.address()));

        // 3) 命令行与工作目录统一转 UTF-16LE（带结尾 NUL）。
        MemorySegment commandLine = allocateUtf16(arena,
            windowsCommandLine(spec.command()));
        MemorySegment workingDir = spec.workingDirectory() == null
            ? MemorySegment.NULL : allocateUtf16(arena, spec.workingDirectory().toString());
        MemorySegment envBlock = MemorySegment.NULL;
        int creationFlags = EXTENDED_STARTUPINFO_PRESENT;
        if (spec.environment() != null && !spec.environment().isEmpty()) {
          envBlock = allocateEnvironment(arena, spec.environment());
          creationFlags |= CREATE_UNICODE_ENVIRONMENT;
        }

        // 4) 创建子进程并挂到 ConPTY。
        MemorySegment processInfo = arena.allocate(24);
        processInfo.fill((byte) 0);
        boolean created = api.createProcessW(
            MemorySegment.NULL, commandLine, MemorySegment.NULL, MemorySegment.NULL,
            0, creationFlags,
            envBlock, workingDir, startupInfo, processInfo);
        // 输入读端 / 输出写端必须等 CreateProcessW 之后再关，否则 conhost 提前看到 EOF。
        api.closeHandle(hInRead);
        api.closeHandle(hOutWrite);
        hInRead = 0;
        hOutWrite = 0;
        if (!created) {
          throw api.error("CreateProcessW");
        }
        processHandle = processInfo.get(HANDLE, 0).address();
        threadHandle = processInfo.get(HANDLE, 8).address();

        // 5) Job Object：关闭句柄时自动结束整棵进程树。
        jobHandle = api.createJobObject();
        if (jobHandle != 0) {
          MemorySegment jobInfo = arena.allocate(JOB_EXTENDED_LIMIT_INFO_SIZE);
          jobInfo.set(DWORD, JOB_BASIC_LIMIT_FLAGS_OFFSET, JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE);
          boolean configured = api.setInformationJobObject(jobHandle,
              JOB_OBJECT_EXTENDED_LIMIT_INFORMATION_CLASS, jobInfo,
              (int) JOB_EXTENDED_LIMIT_INFO_SIZE);
          if (!configured || !api.assignProcessToJobObject(jobHandle, processHandle)) {
            // 嵌套 Job 受限时退化为只杀子进程；不阻断会话启动。
            api.closeHandle(jobHandle);
            jobHandle = 0;
          }
        }

        return new Session(api, hpc, hInWrite, hOutRead, processHandle, threadHandle, jobHandle);
      } catch (IOException | RuntimeException error) {
        // 若异常发生在 CreateProcessW 之前，输入读端 / 输出写端还没关闭。
        api.closeHandle(hInRead);
        api.closeHandle(hOutWrite);
        if (jobHandle != 0) {
          api.closeHandle(jobHandle);
        }
        if (threadHandle != 0) {
          api.closeHandle(threadHandle);
        }
        if (processHandle != 0) {
          api.terminateProcess(processHandle, 1);
          api.closeHandle(processHandle);
        }
        api.closePseudoConsole(hpc);
        api.closeHandle(hInWrite);
        api.closeHandle(hOutRead);
        throw error;
      } finally {
        if (attrInitialized) {
          api.deleteProcThreadAttributeList(attrList);
        }
      }
    }
  }

  /**
   * 把列 / 行打包成 COORD（short X, short Y），Windows x64 按 32 位寄存器传值。
   */
  private static int packCoord(int cols, int rows) {
    return (cols & 0xffff) | ((rows & 0xffff) << 16);
  }

  /** 从 HANDLE* 输出缓冲里取出句柄地址。 */
  private static long handleOf(MemorySegment pointerToHandle) {
    return pointerToHandle.get(HANDLE, 0).address();
  }

  /** 分配带 NUL 结尾的 UTF-16LE 字符串。 */
  private static MemorySegment allocateUtf16(Arena arena, String text) {
    byte[] bytes = (text + "\0").getBytes(StandardCharsets.UTF_16LE);
    MemorySegment segment = arena.allocate(bytes.length);
    MemorySegment.copy(bytes, 0, segment, ValueLayout.JAVA_BYTE, 0, bytes.length);
    return segment;
  }

  /** 构造 CreateProcessW 需要的 UTF-16LE 环境块（覆盖父进程环境指定键）。 */
  private static MemorySegment allocateEnvironment(Arena arena, Map<String, String> overrides) {
    Map<String, String> merged = new LinkedHashMap<>();
    for (Map.Entry<String, String> entry : System.getenv().entrySet()) {
      merged.put(entry.getKey().toUpperCase(Locale.ROOT), entry.getKey() + "=" + entry.getValue());
    }
    for (Map.Entry<String, String> entry : overrides.entrySet()) {
      if (entry.getKey() != null && entry.getValue() != null) {
        merged.put(entry.getKey().toUpperCase(Locale.ROOT),
            entry.getKey() + "=" + entry.getValue());
      }
    }
    List<String> lines = new ArrayList<>(merged.values());
    lines.sort(Comparator.comparing(s -> s.toUpperCase(Locale.ROOT)));
    StringBuilder block = new StringBuilder();
    for (String line : lines) {
      block.append(line).append('\0');
    }
    block.append('\0');
    byte[] bytes = block.toString().getBytes(StandardCharsets.UTF_16LE);
    MemorySegment segment = arena.allocate(bytes.length);
    MemorySegment.copy(bytes, 0, segment, ValueLayout.JAVA_BYTE, 0, bytes.length);
    return segment;
  }

  /**
   * 按 Windows 命令行规则拼接参数（含引号与反斜杠转义）。
   *
   * @param command 参数列表
   * @return 命令行字符串
   */
  static String windowsCommandLine(List<String> command) {
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < command.size(); i++) {
      if (i > 0) {
        out.append(' ');
      }
      out.append(quoteArgument(command.get(i)));
    }
    return out.toString();
  }

  /** 单个参数的 Windows 引号转义。 */
  private static String quoteArgument(String arg) {
    if (arg == null) {
      return "\"\"";
    }
    boolean needsQuotes = arg.isEmpty();
    for (int i = 0; i < arg.length(); i++) {
      char ch = arg.charAt(i);
      if (ch == ' ' || ch == '\t' || ch == '\n' || ch == '\u000B' || ch == '"') {
        needsQuotes = true;
        break;
      }
    }
    if (!needsQuotes) {
      return arg;
    }
    StringBuilder out = new StringBuilder("\"");
    int backslashes = 0;
    for (int i = 0; i < arg.length(); i++) {
      char ch = arg.charAt(i);
      if (ch == '\\') {
        backslashes++;
      } else if (ch == '"') {
        out.append("\\".repeat(backslashes * 2 + 1)).append('"');
        backslashes = 0;
      } else {
        if (backslashes > 0) {
          out.append("\\".repeat(backslashes));
          backslashes = 0;
        }
        out.append(ch);
      }
    }
    if (backslashes > 0) {
      out.append("\\".repeat(backslashes * 2));
    }
    out.append('"');
    return out.toString();
  }

  /** Windows 原生 API 的函数句柄缓存。 */
  private static final class NativeApi {

    private static final NativeApi INSTANCE;

    static {
      try {
        INSTANCE = new NativeApi();
      } catch (Throwable error) {
        throw new ExceptionInInitializerError(error);
      }
    }

    private final Arena arena = Arena.ofAuto();
    private final Linker linker = Linker.nativeLinker();

    final MethodHandle createPipe;
    final MethodHandle closeHandle;
    final MethodHandle createPseudoConsole;
    final MethodHandle resizePseudoConsole;
    final MethodHandle closePseudoConsole;
    final MethodHandle initializeProcThreadAttributeList;
    final MethodHandle updateProcThreadAttribute;
    final MethodHandle deleteProcThreadAttributeList;
    final MethodHandle createProcessW;
    final MethodHandle waitForSingleObject;
    final MethodHandle getExitCodeProcess;
    final MethodHandle terminateProcess;
    final MethodHandle cancelIoEx;
    final MethodHandle readFile;
    final MethodHandle writeFile;
    final MethodHandle createJobObjectW;
    final MethodHandle setInformationJobObject;
    final MethodHandle assignProcessToJobObject;
    final MethodHandle terminateJobObject;
    final MethodHandle getLastError;

    private NativeApi() {
      SymbolLookup kernel32 = loadKernel32();
      createPipe = downcall(kernel32, "CreatePipe",
          FunctionDescriptor.of(DWORD, HANDLE, HANDLE, HANDLE, DWORD));
      closeHandle = downcall(kernel32, "CloseHandle",
          FunctionDescriptor.of(DWORD, HANDLE));
      createPseudoConsole = downcall(kernel32, "CreatePseudoConsole",
          FunctionDescriptor.of(DWORD, DWORD, HANDLE, HANDLE, DWORD, HANDLE));
      resizePseudoConsole = downcall(kernel32, "ResizePseudoConsole",
          FunctionDescriptor.of(DWORD, HANDLE, DWORD));
      closePseudoConsole = downcall(kernel32, "ClosePseudoConsole",
          FunctionDescriptor.ofVoid(HANDLE));
      initializeProcThreadAttributeList = downcall(kernel32, "InitializeProcThreadAttributeList",
          FunctionDescriptor.of(DWORD, HANDLE, DWORD, DWORD, HANDLE));
      updateProcThreadAttribute = downcall(kernel32, "UpdateProcThreadAttribute",
          FunctionDescriptor.of(DWORD, HANDLE, DWORD, SIZE_T, HANDLE, SIZE_T, HANDLE, HANDLE));
      deleteProcThreadAttributeList = downcall(kernel32, "DeleteProcThreadAttributeList",
          FunctionDescriptor.ofVoid(HANDLE));
      createProcessW = downcall(kernel32, "CreateProcessW",
          FunctionDescriptor.of(DWORD, HANDLE, HANDLE, HANDLE, HANDLE, DWORD, DWORD,
              HANDLE, HANDLE, HANDLE, HANDLE));
      waitForSingleObject = downcall(kernel32, "WaitForSingleObject",
          FunctionDescriptor.of(DWORD, HANDLE, DWORD));
      getExitCodeProcess = downcall(kernel32, "GetExitCodeProcess",
          FunctionDescriptor.of(DWORD, HANDLE, HANDLE));
      terminateProcess = downcall(kernel32, "TerminateProcess",
          FunctionDescriptor.of(DWORD, HANDLE, DWORD));
      cancelIoEx = downcall(kernel32, "CancelIoEx",
          FunctionDescriptor.of(DWORD, HANDLE, HANDLE));
      readFile = downcall(kernel32, "ReadFile",
          FunctionDescriptor.of(DWORD, HANDLE, HANDLE, DWORD, HANDLE, HANDLE));
      writeFile = downcall(kernel32, "WriteFile",
          FunctionDescriptor.of(DWORD, HANDLE, HANDLE, DWORD, HANDLE, HANDLE));
      createJobObjectW = downcall(kernel32, "CreateJobObjectW",
          FunctionDescriptor.of(HANDLE, HANDLE, HANDLE));
      setInformationJobObject = downcall(kernel32, "SetInformationJobObject",
          FunctionDescriptor.of(DWORD, HANDLE, DWORD, HANDLE, DWORD));
      assignProcessToJobObject = downcall(kernel32, "AssignProcessToJobObject",
          FunctionDescriptor.of(DWORD, HANDLE, HANDLE));
      terminateJobObject = downcall(kernel32, "TerminateJobObject",
          FunctionDescriptor.of(DWORD, HANDLE, DWORD));
      getLastError = downcall(kernel32, "GetLastError",
          FunctionDescriptor.of(DWORD));
    }

    static NativeApi get() {
      return INSTANCE;
    }

    private static SymbolLookup loadKernel32() {
      String windir = System.getenv("SystemRoot");
      if (windir != null && !windir.isBlank()) {
        Path path = Path.of(windir, "System32", "kernel32.dll");
        if (Files.exists(path)) {
          return SymbolLookup.libraryLookup(path.toAbsolutePath(), Arena.ofAuto());
        }
      }
      return SymbolLookup.libraryLookup("kernel32.dll", Arena.ofAuto());
    }

    private MethodHandle downcall(SymbolLookup lookup, String name, FunctionDescriptor descriptor) {
      MemorySegment symbol = lookup.find(name)
          .orElseThrow(() -> new IllegalStateException("kernel32 缺少导出函数：" + name));
      return linker.downcallHandle(symbol, descriptor);
    }

    int invokeInt(MethodHandle handle, Object... args) throws IOException {
      try {
        return (int) handle.invokeWithArguments(args);
      } catch (Throwable error) {
        throw new IOException("Windows 原生调用失败：" + error.getMessage(), error);
      }
    }

    void invokeVoid(MethodHandle handle, Object... args) throws IOException {
      try {
        handle.invokeWithArguments(args);
      } catch (Throwable error) {
        throw new IOException("Windows 原生调用失败：" + error.getMessage(), error);
      }
    }

    long invokeHandle(MethodHandle handle, Object... args) throws IOException {
      try {
        MemorySegment result = (MemorySegment) handle.invokeWithArguments(args);
        return result == null ? 0 : result.address();
      } catch (Throwable error) {
        throw new IOException("Windows 原生调用失败：" + error.getMessage(), error);
      }
    }

    boolean createPipe(MemorySegment readOut, MemorySegment writeOut) throws IOException {
      return invokeInt(createPipe, readOut, writeOut, MemorySegment.NULL, PIPE_BUFFER_SIZE) != 0;
    }

    void closeHandle(long handle) {
      if (handle == 0) {
        return;
      }
      try {
        invokeInt(closeHandle, MemorySegment.ofAddress(handle));
      } catch (IOException ignored) {
        // 关闭路径不再向上抛错
      }
    }

    int createPseudoConsole(int coord, MemorySegment inRead, MemorySegment outWrite,
                            int flags, MemorySegment hpcOut) throws IOException {
      return invokeInt(createPseudoConsole, coord, inRead, outWrite, flags, hpcOut);
    }

    int resizePseudoConsole(long hpc, int coord) throws IOException {
      return invokeInt(resizePseudoConsole, MemorySegment.ofAddress(hpc), coord);
    }

    void closePseudoConsole(long hpc) {
      if (hpc == 0) {
        return;
      }
      try {
        invokeVoid(closePseudoConsole, MemorySegment.ofAddress(hpc));
      } catch (IOException ignored) {
        // 关闭路径不再向上抛错
      }
    }

    boolean initializeProcThreadAttributeList(MemorySegment list, int count, int flags,
                                              MemorySegment sizePtr) throws IOException {
      return invokeInt(initializeProcThreadAttributeList, list, count, flags, sizePtr) != 0;
    }

    boolean updateProcThreadAttribute(MemorySegment list, int flags, long attribute,
                                      MemorySegment value, long valueSize) throws IOException {
      return invokeInt(updateProcThreadAttribute, list, flags, attribute, value, valueSize,
          MemorySegment.NULL, MemorySegment.NULL) != 0;
    }

    void deleteProcThreadAttributeList(MemorySegment list) {
      try {
        invokeVoid(deleteProcThreadAttributeList, list);
      } catch (IOException ignored) {
        // 清理路径不再向上抛错
      }
    }

    boolean createProcessW(MemorySegment application, MemorySegment commandLine,
                           MemorySegment processAttrs, MemorySegment threadAttrs,
                           int inheritHandles, int flags, MemorySegment environment,
                           MemorySegment currentDirectory, MemorySegment startupInfo,
                           MemorySegment processInfo) throws IOException {
      return invokeInt(createProcessW, application, commandLine, processAttrs, threadAttrs,
          inheritHandles, flags, environment, currentDirectory, startupInfo, processInfo) != 0;
    }

    int waitForSingleObject(long handle, int milliseconds) throws IOException {
      return invokeInt(waitForSingleObject, MemorySegment.ofAddress(handle), milliseconds);
    }

    boolean getExitCodeProcess(long process, MemorySegment exitCodePtr) throws IOException {
      return invokeInt(getExitCodeProcess, MemorySegment.ofAddress(process), exitCodePtr) != 0;
    }

    void terminateProcess(long process, int exitCode) {
      if (process == 0) {
        return;
      }
      try {
        invokeInt(terminateProcess, MemorySegment.ofAddress(process), exitCode);
      } catch (IOException ignored) {
        // 终止路径不再向上抛错
      }
    }

    void cancelIoEx(long handle) {
      if (handle == 0) {
        return;
      }
      try {
        invokeInt(cancelIoEx, MemorySegment.ofAddress(handle), MemorySegment.NULL);
      } catch (IOException ignored) {
        // 取消路径不再向上抛错
      }
    }

    int readFile(long handle, MemorySegment buffer, int length, MemorySegment readPtr)
        throws IOException {
      return invokeInt(readFile, MemorySegment.ofAddress(handle), buffer, length, readPtr,
          MemorySegment.NULL);
    }

    int writeFile(long handle, MemorySegment buffer, int length, MemorySegment writtenPtr)
        throws IOException {
      return invokeInt(writeFile, MemorySegment.ofAddress(handle), buffer, length, writtenPtr,
          MemorySegment.NULL);
    }

    long createJobObject() throws IOException {
      return invokeHandle(createJobObjectW, MemorySegment.NULL, MemorySegment.NULL);
    }

    boolean setInformationJobObject(long job, int infoClass, MemorySegment info, int length)
        throws IOException {
      return invokeInt(setInformationJobObject, MemorySegment.ofAddress(job), infoClass, info,
          length) != 0;
    }

    boolean assignProcessToJobObject(long job, long process) throws IOException {
      return invokeInt(assignProcessToJobObject, MemorySegment.ofAddress(job),
          MemorySegment.ofAddress(process)) != 0;
    }

    void terminateJobObject(long job, int exitCode) {
      if (job == 0) {
        return;
      }
      try {
        invokeInt(terminateJobObject, MemorySegment.ofAddress(job), exitCode);
      } catch (IOException ignored) {
        // 终止路径不再向上抛错
      }
    }

    int lastError() {
      try {
        return invokeInt(getLastError);
      } catch (IOException ignored) {
        return -1;
      }
    }

    IOException error(String operation) {
      int code = lastError();
      return new IOException(operation + " 失败：GetLastError=" + code);
    }
  }

  /** 单个 ConPTY 会话。 */
  private static final class Session implements PtySession {

    private final NativeApi api;
    private final long hpc;
    private final long hInWrite;
    private final long hOutRead;
    private final long hProcess;
    private final long hThread;
    private final long hJob;
    private final Object writeLock = new Object();
    private final Object closeLock = new Object();
    private volatile boolean closed;

    Session(NativeApi api, long hpc, long hInWrite, long hOutRead,
            long hProcess, long hThread, long hJob) {
      this.api = api;
      this.hpc = hpc;
      this.hInWrite = hInWrite;
      this.hOutRead = hOutRead;
      this.hProcess = hProcess;
      this.hThread = hThread;
      this.hJob = hJob;
    }

    @Override
    public void write(byte[] data) throws IOException {
      if (data == null || data.length == 0) {
        return;
      }
      synchronized (writeLock) {
        if (closed) {
          throw new IOException("PTY 会话已关闭");
        }
        try (Arena arena = Arena.ofConfined()) {
          MemorySegment writtenPtr = arena.allocate(DWORD);
          int offset = 0;
          while (offset < data.length) {
            int chunk = Math.min(READ_BUFFER_SIZE, data.length - offset);
            MemorySegment buffer = arena.allocate(chunk);
            MemorySegment.copy(data, offset, buffer, ValueLayout.JAVA_BYTE, 0, chunk);
            int ok = api.writeFile(hInWrite, buffer, chunk, writtenPtr);
            if (ok == 0) {
              int code = api.lastError();
              if (closed || code == ERROR_BROKEN_PIPE || code == ERROR_NO_DATA) {
                throw new IOException("PTY 输入已关闭（错误码 " + code + "）");
              }
              throw new IOException("WriteFile 失败：GetLastError=" + code);
            }
            int n = writtenPtr.get(DWORD, 0);
            if (n <= 0) {
              throw new IOException("WriteFile 写入了 0 字节");
            }
            offset += n;
          }
        }
      }
    }

    @Override
    public byte[] read() throws IOException {
      if (closed) {
        return null;
      }
      try (Arena arena = Arena.ofConfined()) {
        MemorySegment buffer = arena.allocate(READ_BUFFER_SIZE);
        MemorySegment readPtr = arena.allocate(DWORD);
        int ok = api.readFile(hOutRead, buffer, READ_BUFFER_SIZE, readPtr);
        if (ok == 0) {
          int code = api.lastError();
          if (closed || code == ERROR_BROKEN_PIPE || code == ERROR_NO_DATA
              || code == ERROR_OPERATION_ABORTED) {
            return null;
          }
          throw new IOException("ReadFile 失败：GetLastError=" + code);
        }
        int count = readPtr.get(DWORD, 0);
        if (count <= 0) {
          return new byte[0];
        }
        byte[] result = new byte[count];
        MemorySegment.copy(buffer, ValueLayout.JAVA_BYTE, 0, result, 0, count);
        return result;
      }
    }

    @Override
    public void resize(int cols, int rows) throws IOException {
      PtySize size = new PtySize(cols, rows);
      if (closed) {
        return;
      }
      int hr = api.resizePseudoConsole(hpc, packCoord(size.cols(), size.rows()));
      if (hr < 0) {
        throw new IOException("ResizePseudoConsole 失败：HRESULT=0x" + Integer.toHexString(hr));
      }
    }

    @Override
    public boolean isAlive() {
      if (closed || hProcess == 0) {
        return false;
      }
      try {
        int wait = api.waitForSingleObject(hProcess, 0);
        return wait == WAIT_TIMEOUT;
      } catch (IOException error) {
        return false;
      }
    }

    @Override
    public int exitCode() {
      if (closed || hProcess == 0) {
        return -1;
      }
      try {
        if (api.waitForSingleObject(hProcess, 0) != WAIT_OBJECT_0) {
          return -1;
        }
        try (Arena arena = Arena.ofConfined()) {
          MemorySegment codePtr = arena.allocate(DWORD);
          if (!api.getExitCodeProcess(hProcess, codePtr)) {
            return -1;
          }
          return codePtr.get(DWORD, 0);
        }
      } catch (IOException error) {
        return -1;
      }
    }

    @Override
    public void terminate() {
      if (closed) {
        return;
      }
      if (hJob != 0) {
        api.terminateJobObject(hJob, 1);
      }
      api.terminateProcess(hProcess, 1);
    }

    @Override
    public void close() {
      synchronized (closeLock) {
        if (closed) {
          return;
        }
        closed = true;
        if (hJob != 0) {
          api.terminateJobObject(hJob, 1);
        }
        api.terminateProcess(hProcess, 1);
        api.cancelIoEx(hOutRead);
        api.closeHandle(hInWrite);
        api.closePseudoConsole(hpc);
        api.closeHandle(hOutRead);
        api.closeHandle(hThread);
        api.closeHandle(hProcess);
        api.closeHandle(hJob);
      }
    }
  }
}