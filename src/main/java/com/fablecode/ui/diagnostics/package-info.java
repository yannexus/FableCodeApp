/**
 * 底部辅助抽屉：Activity / Output / Logs 三个页签与各自的只读视图。
 *
 * <p>抽屉只吸收已经脱敏的展示数据：活动来自对话流同一份 {@code ToolActivity} 模型，
 * 日志来自 {@code LogSystem} 的内存环形缓冲（不读磁盘文件），Output 来自 Agent stderr
 * 的脱敏内存视图。视图不认识 ACP 协议字段，也不做 IO。</p>
 */
package com.fablecode.ui.diagnostics;
