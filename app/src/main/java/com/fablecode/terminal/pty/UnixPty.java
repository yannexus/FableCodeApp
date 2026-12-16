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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Unix（Linux / macOS）伪终端后端（Java 25 FFM）。
 *
 * <p>用 {@code openpty} 创建主 / 从伪终端，用 {@code posix_spawnp} 在子进程中通过
 * {@code posix_spawn_file_actions_addopen} 打开从终端路径并挂到 0/1/2 上；同时设置
 * {@code POSIX_SPAWN_SETSID} 让子进程成为新会话首进程，首次打开从终端时自动获得控制终端，
 * 这样 Shell 的作业控制、Ctrl+C、窗口尺寸变化（TIOCSWINSZ）都能正常工作。</p>
 *
 * <p>主终端 fd 设为非阻塞，配合 {@code poll} 实现可被关闭操作唤醒的阻塞读取；进程组用
 * {@code kill(-pid, SIGKILL)} 回收，退出状态用 {@code waitpid(WNOHANG)} 轮询并缓存。</p>
 */
final class UnixPty {

  /** 单次阻塞读取的最大字节数。 */
  private static final int READ_BUFFER_SIZE = 16 * 1024;

  /** read / write 的 poll 等待上限（毫秒）：决定 close / write 的响应延迟。 */
  private static final int IO_POLL_TIMEOUT_MS = 20;

  /** 关闭时等待子进程被回收的最长时间（毫秒）。 */
  private static final long CLOSE_REAP_TIMEOUT_NANOS = 200_000_000L;

  /** 关闭时轮询 waitpid 的间隔（毫秒）。 */
  private static final long REAP_POLL_INTERVAL_MS = 2;

  private static final String OS_NAME =
      System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
  private static final boolean LINUX = OS_NAME.contains("linux");
  private static final boolean MAC = OS_NAME.contains("mac") || OS_NAME.contains("darwin");

  /** open / dup2 常用常量（Linux / macOS 一致）。 */
  private static final int O_RDWR = 2;
  private static final int F_DUPFD = 0;
  private static final int F_SETFD = 2;
  private static final int FD_CLOEXEC = 1;

  /** 关闭子进程时使用的信号。 */
  private static final int SIGKILL = 9;

  /** waitpid 选项。 */
  private static final int WNOHANG = 1;

  /** errno 常量。 */
  private static final int EINTR = 4;
  private static final int EIO = 5;
  private static final int EBADF = 9;
  private static final int ECHILD = 10;

  /** poll 事件位（Linux / macOS 一致）。 */
  private static final short POLLIN = 0x0001;
  private static final short POLLOUT = 0x0004;
  private static final short POLLERR = 0x0008;
  private static final short POLLHUP = 0x0010;
  private static final short POLLNVAL = 0x0020;

  private static final ValueLayout.OfInt C_INT = ValueLayout.JAVA_INT;
  private static final ValueLayout.OfLong C_LONG = ValueLayout.JAVA_LONG;
  private static final ValueLayout.OfShort C_SHORT = ValueLayout.JAVA_SHORT;
  private static final AddressLayout C_POINTER = ValueLayout.ADDRESS;

  private UnixPty() {
  }

  /**
   * 当前平台是否提供可用的 Unix PTY 实现（仅 Linux / macOS）。
   *
   * @return true 表示可以打开 PTY 会话
   */
  static boolean isSupported() {
    if (!LINUX && !MAC) {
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
   * 打开 Unix PTY 会话。
   *
   * @param spec 启动参数
   * @return PTY 会话
   * @throws IOException 任一原生步骤失败
   */
  static PtySession open(PtySpec spec) throws IOException {
    if (spec == null) {
      throw new IllegalArgumentException("PTY 启动参数不能为空");
    }
    NativeApi api;
    try {
      api = NativeApi.get();
    } catch (Throwable error) {
      throw new IOException("当前系统不支持 Unix PTY", error);
    }

    int masterFd = -1;
    int slaveFd = -1;
    int childPid = 0;

    try (Arena arena = Arena.ofConfined()) {
      MemorySegment masterPtr = arena.allocate(C_INT);
      MemorySegment slavePtr = arena.allocate(C_INT);
      MemorySegment nameBuf = arena.allocate(256);
      nameBuf.fill((byte) 0);
      MemorySegment winsize = arena.allocate(8);
      winsize.fill((byte) 0);
      winsize.set(C_SHORT, 0, (short) spec.size().rows());
      winsize.set(C_SHORT, 2, (short) spec.size().cols());

      int rc = api.openPty(masterPtr, slavePtr, nameBuf, MemorySegment.NULL, winsize);
      if (rc != 0) {
        throw api.error("openpty");
      }
      masterFd = masterPtr.get(C_INT, 0);
      slaveFd = slavePtr.get(C_INT, 0);
      if (masterFd < 0 || slaveFd < 0) {
        throw new IOException("openpty 返回了无效文件描述符：" + masterFd + "/" + slaveFd);
      }
      masterFd = api.prepareFd(masterFd, "master");
      slaveFd = api.prepareFd(slaveFd, "slave");
      if (masterFd == slaveFd) {
        throw new IOException("openpty 返回了重复的文件描述符：" + masterFd);
      }
      api.setNonBlocking(masterFd);
      String slavePath = nameBuf.getString(0, StandardCharsets.UTF_8);
      if (slavePath.isEmpty()) {
        throw new IOException("openpty 未返回从终端路径");
      }

      // 工作目录：优先用 posix_spawn_file_actions_addchdir_np；旧 libc 缺失时用 /bin/sh 包装。
      List<String> command = spec.command();
      String cwd = spec.workingDirectory() == null
          ? null : spec.workingDirectory().toAbsolutePath().normalize().toString();
      if (cwd != null && api.addChdir == null) {
        List<String> wrapped = new ArrayList<>(command.size() + 5);
        wrapped.add("/bin/sh");
        wrapped.add("-c");
        wrapped.add("cd \"$1\" || exit 126; shift; exec \"$@\"");
        wrapped.add("sh");
        wrapped.add(cwd);
        wrapped.addAll(command);
        command = wrapped;
        cwd = null;
      }

      // 把命令行、环境、路径编码成 C 字符串 / 指针数组。
      MemorySegment exe = api.allocateCString(arena, command.get(0));
      MemorySegment argv = arena.allocate(C_POINTER, command.size() + 1L);
      for (int i = 0; i < command.size(); i++) {
        argv.setAtIndex(C_POINTER, i, api.allocateCString(arena, command.get(i)));
      }
      argv.setAtIndex(C_POINTER, command.size(), MemorySegment.NULL);

      List<String> envLines = buildEnvironment(spec.environment());
      MemorySegment envp = arena.allocate(C_POINTER, envLines.size() + 1L);
      for (int i = 0; i < envLines.size(); i++) {
        envp.setAtIndex(C_POINTER, i, api.allocateCString(arena, envLines.get(i)));
      }
      envp.setAtIndex(C_POINTER, envLines.size(), MemorySegment.NULL);

      MemorySegment slavePathSeg = api.allocateCString(arena, slavePath);
      MemorySegment cwdSeg = cwd == null ? MemorySegment.NULL : api.allocateCString(arena, cwd);

      // 不透明结构体：glibc 为内嵌 struct（最大约 336 字节），macOS 为单个指针；
      // 统一给 512 字节零初始化、8 字节对齐的缓冲区即可兼容两者。
      MemorySegment fileActions = arena.allocate(512, 8);
      fileActions.fill((byte) 0);
      MemorySegment attrs = arena.allocate(512, 8);
      attrs.fill((byte) 0);
      boolean fileActionsReady = false;
      boolean attrsReady = false;
      try {
        api.checkSpawnCode(api.fileActionsInit(fileActions), "posix_spawn_file_actions_init");
        fileActionsReady = true;
        api.checkSpawnCode(
            api.fileActionsAddOpen(fileActions, 0, slavePathSeg, O_RDWR, 0),
            "posix_spawn_file_actions_addopen");
        api.checkSpawnCode(api.fileActionsAddDup2(fileActions, 0, 1),
            "posix_spawn_file_actions_adddup2");
        api.checkSpawnCode(api.fileActionsAddDup2(fileActions, 0, 2),
            "posix_spawn_file_actions_adddup2");
        if (cwdSeg.address() != 0) {
          api.checkSpawnCode(api.fileActionsAddChdir(fileActions, cwdSeg),
              "posix_spawn_file_actions_addchdir_np");
        }
        // 防止子进程继承主 / 从终端 fd，否则父进程关闭主端后从端仍被持有，读不到 EOF。
        api.checkSpawnCode(api.fileActionsAddClose(fileActions, masterFd),
            "posix_spawn_file_actions_addclose");
        api.checkSpawnCode(api.fileActionsAddClose(fileActions, slaveFd),
            "posix_spawn_file_actions_addclose");

        api.checkSpawnCode(api.attrInit(attrs), "posix_spawnattr_init");
        attrsReady = true;
        int flags = NativeApi.SPAWN_SETSIGDEF | NativeApi.SPAWN_SETSIGMASK | api.spawnSetsidFlag;
        api.checkSpawnCode(api.attrSetFlags(attrs, (short) flags), "posix_spawnattr_setflags");
        MemorySegment sigDefault = arena.allocate(128);
        sigDefault.fill((byte) 0xFF);
        MemorySegment sigMask = arena.allocate(128);
        sigMask.fill((byte) 0);
        api.checkSpawnCode(api.attrSetSigDefault(attrs, sigDefault),
            "posix_spawnattr_setsigdefault");
        api.checkSpawnCode(api.attrSetSigMask(attrs, sigMask), "posix_spawnattr_setsigmask");

        MemorySegment pidPtr = arena.allocate(C_INT);
        int spawnError = api.posixSpawnp(pidPtr, exe, fileActions, attrs, argv, envp);
        if (spawnError != 0) {
          throw api.errorCode("posix_spawnp", spawnError);
        }
        childPid = pidPtr.get(C_INT, 0);
        if (childPid <= 0) {
          throw new IOException("posix_spawnp 返回了无效进程号：" + childPid);
        }
        // 父进程必须立即关闭从端，否则主端永远不会读到 EOF / EIO。
        api.closeFdQuietly(slaveFd);
        slaveFd = -1;

        Session session = new Session(api, masterFd, childPid);
        masterFd = -1;
        childPid = 0;
        return session;
      } finally {
        if (fileActionsReady) {
          api.fileActionsDestroyQuietly(fileActions);
        }
        if (attrsReady) {
          api.attrDestroyQuietly(attrs);
        }
      }
    } finally {
      if (slaveFd >= 0) {
        api.closeFdQuietly(slaveFd);
      }
      if (masterFd >= 0) {
        api.closeFdQuietly(masterFd);
      }
      if (childPid > 0) {
        api.killQuietly(-childPid, SIGKILL);
        api.killQuietly(childPid, SIGKILL);
      }
    }
  }

  /**
   * 合并父进程环境与覆盖项，返回 {@code KEY=VALUE} 列表（按 key 排序，保证顺序稳定）。
   *
   * @param overrides 追加 / 覆盖的环境变量
   * @return 环境变量行
   */
  static List<String> buildEnvironment(Map<String, String> overrides) {
    Map<String, String> merged = new LinkedHashMap<>();
    for (Map.Entry<String, String> entry : System.getenv().entrySet()) {
      if (entry.getKey() != null && entry.getValue() != null) {
        merged.put(entry.getKey(), entry.getValue());
      }
    }
    if (overrides != null) {
      for (Map.Entry<String, String> entry : overrides.entrySet()) {
        String key = entry.getKey();
        String value = entry.getValue();
        if (key == null || key.isEmpty() || key.indexOf('=') >= 0 || value == null) {
          continue;
        }
        merged.put(key, value);
      }
    }
    List<Map.Entry<String, String>> entries = new ArrayList<>(merged.entrySet());
    entries.sort(Comparator.comparing(Map.Entry::getKey));
    List<String> lines = new ArrayList<>(entries.size());
    for (Map.Entry<String, String> entry : entries) {
      if (entry.getKey().indexOf('\0') >= 0 || entry.getValue().indexOf('\0') >= 0) {
        continue;
      }
      lines.add(entry.getKey() + "=" + entry.getValue());
    }
    return lines;
  }

  /**
   * 解码 waitpid 返回的 status（Linux / macOS 位布局一致）。
   *
   * @param status waitpid 写出的原始状态
   * @return 退出码；正常退出取低 8 位，被信号终止返回 128 + 信号；停止 / 未知返回 -1
   */
  static int decodeWaitStatus(int status) {
    int low = status & 0x7f;
    if (low == 0) {
      return (status >> 8) & 0xff;
    }
    if (low == 0x7f) {
      return -1;
    }
    return 128 + low;
  }

  /** Unix 原生 API 的函数句柄缓存。 */
  private static final class NativeApi {

    /** POSIX spawn 标志（Linux / macOS 一致）。 */
    static final int SPAWN_SETSIGDEF = 0x04;
    static final int SPAWN_SETSIGMASK = 0x08;

    private static final NativeApi INSTANCE;

    static {
      try {
        INSTANCE = new NativeApi();
      } catch (Throwable error) {
        throw new ExceptionInInitializerError(error);
      }
    }

    private static final int F_GETFL = 3;
    private static final int F_SETFL = 4;

    private final Arena arena = Arena.ofAuto();
    private final Linker linker = Linker.nativeLinker();
    private final SymbolLookup libc = linker.defaultLookup();

    final int spawnSetsidFlag;
    final long ioctlSetWinsize;
    final int oNonBlock;
    final int eagain;

    final MethodHandle openPty;
    final MethodHandle readCall;
    final MethodHandle writeCall;
    final MethodHandle closeCall;
    final MethodHandle ioctlCall;
    final MethodHandle killCall;
    final MethodHandle waitpidCall;
    final MethodHandle fcntlCall;
    final MethodHandle pollCall;
    final MethodHandle tcGetPgrpCall;
    final MethodHandle posixSpawnpCall;
    final MethodHandle fileActionsInitCall;
    final MethodHandle fileActionsDestroyCall;
    final MethodHandle fileActionsAddOpenCall;
    final MethodHandle fileActionsAddDup2Call;
    final MethodHandle fileActionsAddCloseCall;
    final MethodHandle addChdir;
    final MethodHandle attrInitCall;
    final MethodHandle attrDestroyCall;
    final MethodHandle attrSetFlagsCall;
    final MethodHandle attrSetSigDefaultCall;
    final MethodHandle attrSetSigMaskCall;
    final MethodHandle errnoCall;
    final MethodHandle strerrorCall;

    private NativeApi() {
      spawnSetsidFlag = MAC ? 0x0400 : 0x0080;
      ioctlSetWinsize = MAC ? 0x8008_7467L : 0x5414L;
      oNonBlock = MAC ? 0x0004 : 0x0800;
      eagain = MAC ? 35 : 11;

      openPty = openPtyHandle();
      readCall = downcall("read", FunctionDescriptor.of(C_LONG, C_INT, C_POINTER, C_LONG));
      writeCall = downcall("write", FunctionDescriptor.of(C_LONG, C_INT, C_POINTER, C_LONG));
      closeCall = downcall("close", FunctionDescriptor.of(C_INT, C_INT));
      // ioctl / fcntl 是可变参数函数，声明首个可变参数下标让 FFM 按平台 ABI 传参。
      ioctlCall = downcallVariadic("ioctl",
          FunctionDescriptor.of(C_INT, C_INT, C_LONG, C_POINTER), 2);
      killCall = downcall("kill", FunctionDescriptor.of(C_INT, C_INT, C_INT));
      waitpidCall = downcall("waitpid",
          FunctionDescriptor.of(C_INT, C_INT, C_POINTER, C_INT));
      fcntlCall = downcallVariadic("fcntl",
          FunctionDescriptor.of(C_INT, C_INT, C_INT, C_INT), 2);
      pollCall = downcall("poll",
          FunctionDescriptor.of(C_INT, C_POINTER, C_LONG, C_INT));
      tcGetPgrpCall = optionalDowncall("tcgetpgrp",
          FunctionDescriptor.of(C_INT, C_INT));
      posixSpawnpCall = downcall("posix_spawnp",
          FunctionDescriptor.of(C_INT, C_POINTER, C_POINTER, C_POINTER, C_POINTER,
              C_POINTER, C_POINTER));
      fileActionsInitCall = downcall("posix_spawn_file_actions_init",
          FunctionDescriptor.of(C_INT, C_POINTER));
      fileActionsDestroyCall = downcall("posix_spawn_file_actions_destroy",
          FunctionDescriptor.of(C_INT, C_POINTER));
      fileActionsAddOpenCall = downcall("posix_spawn_file_actions_addopen",
          FunctionDescriptor.of(C_INT, C_POINTER, C_INT, C_POINTER, C_INT, C_INT));
      fileActionsAddDup2Call = downcall("posix_spawn_file_actions_adddup2",
          FunctionDescriptor.of(C_INT, C_POINTER, C_INT, C_INT));
      fileActionsAddCloseCall = downcall("posix_spawn_file_actions_addclose",
          FunctionDescriptor.of(C_INT, C_POINTER, C_INT));
      addChdir = optionalDowncall("posix_spawn_file_actions_addchdir_np",
          FunctionDescriptor.of(C_INT, C_POINTER, C_POINTER));
      attrInitCall = downcall("posix_spawnattr_init",
          FunctionDescriptor.of(C_INT, C_POINTER));
      attrDestroyCall = downcall("posix_spawnattr_destroy",
          FunctionDescriptor.of(C_INT, C_POINTER));
      attrSetFlagsCall = downcall("posix_spawnattr_setflags",
          FunctionDescriptor.of(C_INT, C_POINTER, C_SHORT));
      attrSetSigDefaultCall = downcall("posix_spawnattr_setsigdefault",
          FunctionDescriptor.of(C_INT, C_POINTER, C_POINTER));
      attrSetSigMaskCall = downcall("posix_spawnattr_setsigmask",
          FunctionDescriptor.of(C_INT, C_POINTER, C_POINTER));
      errnoCall = downcall(MAC ? "__error" : "__errno_location",
          FunctionDescriptor.of(C_POINTER));
      strerrorCall = downcall("strerror", FunctionDescriptor.of(C_POINTER, C_INT));
    }

    static NativeApi get() {
      return INSTANCE;
    }

    private MethodHandle openPtyHandle() {
      FunctionDescriptor descriptor = FunctionDescriptor.of(C_INT,
          C_POINTER, C_POINTER, C_POINTER, C_POINTER, C_POINTER);
      java.util.Optional<MemorySegment> symbol = libc.find("openpty");
      if (symbol.isPresent()) {
        return linker.downcallHandle(symbol.get(), descriptor);
      }
      // Linux 旧 glibc / macOS 的 openpty 位于 libutil。
      String[] libraries = MAC
          ? new String[] {"libutil.dylib", "/usr/lib/libutil.dylib"}
          : new String[] {"libutil.so.1", "libutil.so"};
      for (String library : libraries) {
        try {
          SymbolLookup util = SymbolLookup.libraryLookup(library, arena);
          java.util.Optional<MemorySegment> found = util.find("openpty");
          if (found.isPresent()) {
            return linker.downcallHandle(found.get(), descriptor);
          }
        } catch (IllegalArgumentException | UnsatisfiedLinkError ignored) {
          // 尝试下一个库名
        }
      }
      throw new IllegalStateException("无法定位 libc / libutil 中的 openpty");
    }

    private MethodHandle downcall(String name, FunctionDescriptor descriptor) {
      MemorySegment symbol = libc.find(name)
          .orElseThrow(() -> new IllegalStateException("libc 缺少导出函数：" + name));
      return linker.downcallHandle(symbol, descriptor);
    }

    private MethodHandle downcallVariadic(String name, FunctionDescriptor descriptor,
                                          int firstVariadic) {
      MemorySegment symbol = libc.find(name)
          .orElseThrow(() -> new IllegalStateException("libc 缺少导出函数：" + name));
      return linker.downcallHandle(symbol, descriptor,
          Linker.Option.firstVariadicArg(firstVariadic));
    }

    private MethodHandle optionalDowncall(String name, FunctionDescriptor descriptor) {
      return libc.find(name).map(symbol -> linker.downcallHandle(symbol, descriptor))
          .orElse(null);
    }

    MemorySegment allocateCString(Arena target, String text) throws IOException {
      if (text.indexOf('\0') >= 0) {
        throw new IOException("原生参数字符串不能包含 NUL 字符");
      }
      byte[] bytes = (text + "\0").getBytes(StandardCharsets.UTF_8);
      MemorySegment segment = target.allocate(bytes.length);
      MemorySegment.copy(bytes, 0, segment, ValueLayout.JAVA_BYTE, 0, bytes.length);
      return segment;
    }

    /**
     * 把 fd 挪到标准流之外并设置 CLOEXEC，避免从端 fd 恰好是 0/1/2 时被文件动作覆盖。
     */
    int prepareFd(int fd, String which) throws IOException {
      int current = fd;
      boolean duplicated = false;
      if (current <= 2) {
        int moved = fcntl(current, F_DUPFD, 3);
        if (moved < 0) {
          throw error("fcntl(F_DUPFD, " + which + ")");
        }
        current = moved;
        duplicated = true;
      }
      int rc = fcntl(current, F_SETFD, FD_CLOEXEC);
      if (rc < 0) {
        IOException failure = error("fcntl(F_SETFD, " + which + ")");
        if (duplicated) {
          closeFdQuietly(current);
        }
        throw failure;
      }
      if (duplicated) {
        closeFdQuietly(fd);
      }
      return current;
    }

    /** 把主终端设为非阻塞，read / write 由 poll 驱动，关闭时可及时唤醒。 */
    void setNonBlocking(int fd) throws IOException {
      int flags = fcntl(fd, F_GETFL, 0);
      if (flags < 0) {
        throw error("fcntl(F_GETFL)");
      }
      if (fcntl(fd, F_SETFL, flags | oNonBlock) < 0) {
        throw error("fcntl(F_SETFL)");
      }
    }

    int openPty(MemorySegment masterPtr, MemorySegment slavePtr, MemorySegment nameBuf,
                MemorySegment termios, MemorySegment winsize) throws IOException {
      try {
        return (int) openPty.invokeExact(masterPtr, slavePtr, nameBuf, termios, winsize);
      } catch (Throwable error) {
        throw nativeFailure("openpty", error);
      }
    }

    long read(int fd, MemorySegment buffer, long count) throws IOException {
      try {
        return (long) readCall.invokeExact(fd, buffer, count);
      } catch (Throwable error) {
        throw nativeFailure("read", error);
      }
    }

    long write(int fd, MemorySegment buffer, long count) throws IOException {
      try {
        return (long) writeCall.invokeExact(fd, buffer, count);
      } catch (Throwable error) {
        throw nativeFailure("write", error);
      }
    }

    int ioctl(int fd, long request, MemorySegment arg) throws IOException {
      try {
        return (int) ioctlCall.invokeExact(fd, request, arg);
      } catch (Throwable error) {
        throw nativeFailure("ioctl", error);
      }
    }

    int fcntl(int fd, int command, int arg) throws IOException {
      try {
        return (int) fcntlCall.invokeExact(fd, command, arg);
      } catch (Throwable error) {
        throw nativeFailure("fcntl", error);
      }
    }

    int poll(MemorySegment fds, long count, int timeoutMs) throws IOException {
      try {
        return (int) pollCall.invokeExact(fds, count, timeoutMs);
      } catch (Throwable error) {
        throw nativeFailure("poll", error);
      }
    }

    int tcGetPgrp(int fd) {
      if (tcGetPgrpCall == null) {
        return -1;
      }
      try {
        return (int) tcGetPgrpCall.invokeExact(fd);
      } catch (Throwable ignored) {
        return -1;
      }
    }

    int kill(int pid, int signal) {
      try {
        return (int) killCall.invokeExact(pid, signal);
      } catch (Throwable ignored) {
        return -1;
      }
    }

    void killQuietly(int pid, int signal) {
      kill(pid, signal);
    }

    int waitpid(int pid, MemorySegment statusPtr, int options) throws IOException {
      try {
        return (int) waitpidCall.invokeExact(pid, statusPtr, options);
      } catch (Throwable error) {
        throw nativeFailure("waitpid", error);
      }
    }

    void closeFdQuietly(int fd) {
      if (fd < 0) {
        return;
      }
      try {
        int ignored = (int) closeCall.invokeExact(fd);
      } catch (Throwable ignored) {
        // 关闭路径不抛错
      }
    }

    int fileActionsInit(MemorySegment actions) throws IOException {
      try {
        return (int) fileActionsInitCall.invokeExact(actions);
      } catch (Throwable error) {
        throw nativeFailure("posix_spawn_file_actions_init", error);
      }
    }

    int fileActionsAddOpen(MemorySegment actions, int fd, MemorySegment path, int flags,
                           int mode) throws IOException {
      try {
        return (int) fileActionsAddOpenCall.invokeExact(actions, fd, path, flags, mode);
      } catch (Throwable error) {
        throw nativeFailure("posix_spawn_file_actions_addopen", error);
      }
    }

    int fileActionsAddDup2(MemorySegment actions, int from, int to) throws IOException {
      try {
        return (int) fileActionsAddDup2Call.invokeExact(actions, from, to);
      } catch (Throwable error) {
        throw nativeFailure("posix_spawn_file_actions_adddup2", error);
      }
    }

    int fileActionsAddClose(MemorySegment actions, int fd) throws IOException {
      try {
        return (int) fileActionsAddCloseCall.invokeExact(actions, fd);
      } catch (Throwable error) {
        throw nativeFailure("posix_spawn_file_actions_addclose", error);
      }
    }

    int fileActionsAddChdir(MemorySegment actions, MemorySegment path) throws IOException {
      if (addChdir == null) {
        throw new IOException("当前系统缺少 posix_spawn_file_actions_addchdir_np");
      }
      try {
        return (int) addChdir.invokeExact(actions, path);
      } catch (Throwable error) {
        throw nativeFailure("posix_spawn_file_actions_addchdir_np", error);
      }
    }

    void fileActionsDestroyQuietly(MemorySegment actions) {
      if (fileActionsDestroyCall == null) {
        return;
      }
      try {
        int ignored = (int) fileActionsDestroyCall.invokeExact(actions);
      } catch (Throwable ignored) {
        // 清理路径不抛错
      }
    }

    int attrInit(MemorySegment attrs) throws IOException {
      try {
        return (int) attrInitCall.invokeExact(attrs);
      } catch (Throwable error) {
        throw nativeFailure("posix_spawnattr_init", error);
      }
    }

    int attrSetFlags(MemorySegment attrs, short flags) throws IOException {
      try {
        return (int) attrSetFlagsCall.invokeExact(attrs, flags);
      } catch (Throwable error) {
        throw nativeFailure("posix_spawnattr_setflags", error);
      }
    }

    int attrSetSigDefault(MemorySegment attrs, MemorySegment sigDefault) throws IOException {
      try {
        return (int) attrSetSigDefaultCall.invokeExact(attrs, sigDefault);
      } catch (Throwable error) {
        throw nativeFailure("posix_spawnattr_setsigdefault", error);
      }
    }

    int attrSetSigMask(MemorySegment attrs, MemorySegment sigMask) throws IOException {
      try {
        return (int) attrSetSigMaskCall.invokeExact(attrs, sigMask);
      } catch (Throwable error) {
        throw nativeFailure("posix_spawnattr_setsigmask", error);
      }
    }

    void attrDestroyQuietly(MemorySegment attrs) {
      if (attrDestroyCall == null) {
        return;
      }
      try {
        int ignored = (int) attrDestroyCall.invokeExact(attrs);
      } catch (Throwable ignored) {
        // 清理路径不抛错
      }
    }

    int posixSpawnp(MemorySegment pidPtr, MemorySegment path, MemorySegment fileActions,
                    MemorySegment attrs, MemorySegment argv, MemorySegment envp)
        throws IOException {
      try {
        return (int) posixSpawnpCall.invokeExact(pidPtr, path, fileActions, attrs, argv, envp);
      } catch (Throwable error) {
        throw nativeFailure("posix_spawnp", error);
      }
    }

    void checkSpawnCode(int code, String operation) throws IOException {
      if (code != 0) {
        throw errorCode(operation, code);
      }
    }

    int lastError() {
      try {
        MemorySegment ptr = (MemorySegment) errnoCall.invokeExact();
        if (ptr == null || ptr.address() == 0) {
          return -1;
        }
        return ptr.reinterpret(C_INT.byteSize()).get(C_INT, 0);
      } catch (Throwable ignored) {
        return -1;
      }
    }

    String describeError(int code) {
      try {
        MemorySegment message = (MemorySegment) strerrorCall.invokeExact(code);
        if (message != null && message.address() != 0) {
          return message.reinterpret(512).getString(0, StandardCharsets.UTF_8);
        }
      } catch (Throwable ignored) {
        // 退回数字错误码
      }
      return "未知错误";
    }

    IOException nativeFailure(String operation, Throwable error) {
      return new IOException("Unix 原生调用失败：" + operation + "：" + error.getMessage(), error);
    }

    IOException error(String operation) {
      return errorCode(operation, lastError());
    }

    IOException errorCode(String operation, int code) {
      return new IOException(operation + " 失败：" + describeError(code)
          + " (errno=" + code + ")");
    }

    boolean isInterrupted(int code) {
      return code == EINTR;
    }

    boolean isWouldBlock(int code) {
      return code == eagain;
    }

    boolean isClosedIoError(int code) {
      return code == EIO || code == EBADF;
    }
  }

  /** 单个 Unix PTY 会话。 */
  private static final class Session implements PtySession {

    private final NativeApi api;
    private final int pid;

    private final Object ioLock = new Object();
    private final Object stateLock = new Object();
    private final Object closeLock = new Object();

    private volatile boolean closed;
    private int masterFd;
    private boolean reaped;
    private int exitCodeValue = -1;

    Session(NativeApi api, int masterFd, int pid) {
      this.api = api;
      this.masterFd = masterFd;
      this.pid = pid;
    }

    @Override
    public void write(byte[] data) throws IOException {
      if (data == null || data.length == 0) {
        return;
      }
      synchronized (ioLock) {
        if (closed) {
          throw new IOException("PTY 会话已关闭");
        }
        if (masterFd < 0) {
          throw new IOException("PTY 输入已关闭");
        }
        try (Arena arena = Arena.ofConfined()) {
          MemorySegment buffer = arena.allocate(data.length);
          MemorySegment.copy(data, 0, buffer, ValueLayout.JAVA_BYTE, 0, data.length);
          int offset = 0;
          while (offset < data.length) {
            if (closed) {
              throw new IOException("PTY 会话已关闭");
            }
            long written = api.write(masterFd, buffer.asSlice(offset), data.length - offset);
            if (written > 0) {
              offset += (int) written;
              continue;
            }
            int code = api.lastError();
            if (api.isInterrupted(code)) {
              continue;
            }
            if (api.isWouldBlock(code)) {
              waitWritableLocked(arena);
              if (closed) {
                throw new IOException("PTY 会话已关闭");
              }
              continue;
            }
            throw new IOException("写入 PTY 失败：" + api.describeError(code)
                + " (errno=" + code + ")");
          }
        }
      }
    }

    @Override
    public byte[] read() throws IOException {
      while (true) {
        synchronized (ioLock) {
          if (closed || masterFd < 0) {
            return null;
          }
          try (Arena arena = Arena.ofConfined()) {
            MemorySegment pollfd = arena.allocate(8);
            pollfd.set(C_INT, 0, masterFd);
            pollfd.set(C_SHORT, 4, POLLIN);
            pollfd.set(C_SHORT, 6, (short) 0);
            int ready = api.poll(pollfd, 1, IO_POLL_TIMEOUT_MS);
            if (closed) {
              return null;
            }
            if (ready < 0) {
              int code = api.lastError();
              if (api.isInterrupted(code)) {
                continue;
              }
              throw new IOException("poll(PTY) 失败：" + api.describeError(code)
                  + " (errno=" + code + ")");
            }
            if (ready == 0) {
              continue;
            }
            short revents = pollfd.get(C_SHORT, 6);
            if ((revents & (POLLIN | POLLERR | POLLHUP | POLLNVAL)) == 0) {
              continue;
            }
            MemorySegment buffer = arena.allocate(READ_BUFFER_SIZE);
            long count = api.read(masterFd, buffer, READ_BUFFER_SIZE);
            if (count > 0) {
              byte[] result = new byte[(int) count];
              MemorySegment.copy(buffer, ValueLayout.JAVA_BYTE, 0, result, 0, (int) count);
              return result;
            }
            if (count == 0) {
              return null;
            }
            int code = api.lastError();
            if (api.isInterrupted(code)) {
              continue;
            }
            if (api.isWouldBlock(code)) {
              continue;
            }
            if (api.isClosedIoError(code)) {
              return null;
            }
            throw new IOException("读取 PTY 失败：" + api.describeError(code)
                + " (errno=" + code + ")");
          }
        }
      }
    }

    private void waitWritableLocked(Arena arena) throws IOException {
      MemorySegment pollfd = arena.allocate(8);
      pollfd.set(C_INT, 0, masterFd);
      pollfd.set(C_SHORT, 4, POLLOUT);
      pollfd.set(C_SHORT, 6, (short) 0);
      int ready = api.poll(pollfd, 1, IO_POLL_TIMEOUT_MS);
      if (ready < 0) {
        int code = api.lastError();
        if (api.isInterrupted(code)) {
          return;
        }
        throw new IOException("poll(POLLOUT) 失败：" + api.describeError(code)
            + " (errno=" + code + ")");
      }
    }

    @Override
    public void resize(int cols, int rows) throws IOException {
      PtySize size = new PtySize(cols, rows);
      synchronized (ioLock) {
        if (closed || masterFd < 0) {
          return;
        }
        try (Arena arena = Arena.ofConfined()) {
          MemorySegment winsize = arena.allocate(8);
          winsize.fill((byte) 0);
          winsize.set(C_SHORT, 0, (short) size.rows());
          winsize.set(C_SHORT, 2, (short) size.cols());
          int rc = api.ioctl(masterFd, api.ioctlSetWinsize, winsize);
          if (rc != 0) {
            int code = api.lastError();
            throw new IOException("ioctl(TIOCSWINSZ) 失败：" + api.describeError(code)
                + " (errno=" + code + ")");
          }
        }
      }
    }

    @Override
    public boolean isAlive() {
      if (closed) {
        return false;
      }
      synchronized (stateLock) {
        if (reaped) {
          return false;
        }
        return pollWaitLocked();
      }
    }

    @Override
    public int exitCode() {
      if (closed) {
        return -1;
      }
      synchronized (stateLock) {
        if (!reaped && pollWaitLocked()) {
          return -1;
        }
        return reaped ? exitCodeValue : -1;
      }
    }

    /**
     * 非阻塞回收子进程。
     *
     * @return true 表示仍在运行
     */
    private boolean pollWaitLocked() {
      try (Arena arena = Arena.ofConfined()) {
        MemorySegment statusPtr = arena.allocate(C_INT);
        while (true) {
          int result = api.waitpid(pid, statusPtr, WNOHANG);
          if (result == pid) {
            reaped = true;
            exitCodeValue = decodeWaitStatus(statusPtr.get(C_INT, 0));
            return false;
          }
          if (result == 0) {
            return true;
          }
          int code = api.lastError();
          if (api.isInterrupted(code)) {
            continue;
          }
          if (code == ECHILD) {
            // 已经被其他路径回收：标记为已退出，退出码未知。
            reaped = true;
            return false;
          }
          return false;
        }
      } catch (IOException error) {
        return false;
      }
    }

    @Override
    public void terminate() {
      if (closed) {
        return;
      }
      // 先取前台进程组（Shell 作业控制下，前台任务通常在独立进程组里）。
      int foregroundGroup = -1;
      synchronized (ioLock) {
        if (!closed && masterFd >= 0) {
          foregroundGroup = api.tcGetPgrp(masterFd);
        }
      }
      synchronized (stateLock) {
        if (reaped) {
          return;
        }
        if (foregroundGroup > 0 && foregroundGroup != pid) {
          api.killQuietly(-foregroundGroup, SIGKILL);
        }
        api.killQuietly(-pid, SIGKILL);
        api.killQuietly(pid, SIGKILL);
      }
    }

    @Override
    public void close() {
      synchronized (closeLock) {
        if (closed) {
          return;
        }
        closed = true;
        int fd;
        synchronized (ioLock) {
          fd = masterFd;
          masterFd = -1;
        }
        if (fd >= 0) {
          api.closeFdQuietly(fd);
        }
        synchronized (stateLock) {
          if (!reaped) {
            api.killQuietly(-pid, SIGKILL);
            api.killQuietly(pid, SIGKILL);
            reapBrieflyLocked();
          }
        }
      }
    }

    /** 发送 SIGKILL 后短暂等待回收，避免留下僵尸进程。 */
    private void reapBrieflyLocked() {
      try (Arena arena = Arena.ofConfined()) {
        MemorySegment statusPtr = arena.allocate(C_INT);
        long deadline = System.nanoTime() + CLOSE_REAP_TIMEOUT_NANOS;
        while (!reaped) {
          int result = api.waitpid(pid, statusPtr, WNOHANG);
          if (result == pid) {
            reaped = true;
            exitCodeValue = decodeWaitStatus(statusPtr.get(C_INT, 0));
            return;
          }
          if (result < 0) {
            int code = api.lastError();
            if (api.isInterrupted(code)) {
              continue;
            }
            if (code == ECHILD) {
              reaped = true;
            }
            return;
          }
          if (System.nanoTime() >= deadline) {
            return;
          }
          try {
            Thread.sleep(REAP_POLL_INTERVAL_MS);
          } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return;
          }
        }
      } catch (IOException error) {
        // 清理路径不再向上抛错
      }
    }
  }
}