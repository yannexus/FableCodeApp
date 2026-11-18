/**
 * 可观测性层：结构化日志、异步写入、轮转、脱敏与诊断导出。
 *
 * <p>UI、ACP 读线程与 Git 线程不做磁盘 IO，日志统一进入有界队列。</p>
 */
package com.fablecode.logging;
