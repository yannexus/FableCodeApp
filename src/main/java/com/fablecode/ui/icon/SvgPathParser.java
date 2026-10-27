package com.fablecode.ui.icon;

import java.awt.geom.Path2D;

/**
 * SVG path 数据解析器：把 {@code d} 字符串转换为 {@link Path2D.Double}。
 *
 * <p>支持指令：{@code M m}（移动）、{@code L l}（直线）、{@code H h} 与 {@code V v}（水平/垂直直线）、
 * {@code C c}（三次贝塞尔）、{@code S s}（平滑三次贝塞尔）、{@code Q q}（二次贝塞尔）、
 * {@code T t}（平滑二次贝塞尔）、{@code A a}（椭圆弧）、{@code Z z}（闭合子路径）。
 * 同时支持隐式重复指令（如 {@code m6 9 6 6 6-6} 中后两个坐标对按 {@code l} 处理）、
 * 逗号或空白分隔、负号即分隔（{@code 2-2}）、省略整数位的小数（{@code .5}）与指数写法。</p>
 *
 * <p>椭圆弧按 SVG 规范的 endpoint 到 center 参数化求解圆心与扫过角，再用三次贝塞尔曲线拟合，
 * 单段拟合圆心角不超过 90 度，因此不依赖 {@code Arc2D}（其不支持椭圆旋转）。</p>
 *
 * <p>解析失败统一抛出 {@link IllegalArgumentException}，消息中包含指令与其在数据中的起始偏移。</p>
 */
public final class SvgPathParser {

    /** 单段三次贝塞尔拟合允许的最大圆心角（π/2），超过则继续切分以保证精度。 */
    private static final double MAX_ARC_SWEEP = Math.PI / 2.0;

    /** 圆弧转三次贝塞尔的控制点系数基数 4/3，实际系数为 4/3 乘以 tan（Δθ/4）。 */
    private static final double ARC_CONTROL_FACTOR = 4.0 / 3.0;

    /** 完整圆周的弧度值，用于把扫过角归一化到正确方向。 */
    private static final double FULL_TURN = Math.PI * 2.0;

    /**
     * 工具类，禁止实例化。
     */
    private SvgPathParser() {
    }

    /**
     * 解析 SVG path 数据。
     *
     * @param d path 数据，例如 {@code M20 20a2 2 0 0 0 2-2V8Z}
     * @return 与 d 等价的路径，坐标仍为原始视口坐标（不做任何缩放）
     * @throws IllegalArgumentException 数据为空或语法非法，消息中包含指令位置信息
     */
    public static Path2D.Double parse(String d) {
        if (d == null || d.isBlank()) {
            throw new IllegalArgumentException("SVG 路径数据为空，无法解析");
        }
        return new Parser(d).run();
    }

    /**
     * 单次解析的状态机：持有扫描位置、笔位置以及反射所需的控制点。
     */
    private static final class Parser {

        /** 待解析的 path 数据。 */
        private final String data;

        /** 数据长度，避免循环内重复调用 length。 */
        private final int length;

        /** 解析结果。 */
        private final Path2D.Double path = new Path2D.Double();

        /** 当前笔位置 x（视口坐标）。 */
        private double currentX;

        /** 当前笔位置 y（视口坐标）。 */
        private double currentY;

        /** 当前子路径起点 x，Z 闭合后回到该点。 */
        private double startX;

        /** 当前子路径起点 y。 */
        private double startY;

        /** 最近一条三次贝塞尔的第二控制点 x，供 S 反射。 */
        private double cubicCtrlX;

        /** 最近一条三次贝塞尔的第二控制点 y。 */
        private double cubicCtrlY;

        /** 最近一条二次贝塞尔的控制点 x，供 T 反射。 */
        private double quadCtrlX;

        /** 最近一条二次贝塞尔的控制点 y。 */
        private double quadCtrlY;

        /** 当前生效的指令；0 表示尚未出现任何指令。 */
        private char command;

        /** 当前生效指令在数据中的起始偏移，用于报错定位。 */
        private int commandPos;

        /** 最近执行过的指令字符（保留大小写），用于 S 与 T 的反射判断。 */
        private char lastCommand;

        /** 扫描位置。 */
        private int pos;

        /**
         * 绑定待解析数据。
         *
         * @param data 非空的 path 数据
         */
        private Parser(String data) {
            this.data = data;
            this.length = data.length();
        }

        /**
         * 逐条指令扫描，直到数据结束。
         *
         * @return 解析得到的路径
         */
        private Path2D.Double run() {
            while (true) {
                skipSeparators();
                if (pos >= length) {
                    return path;
                }
                char ch = data.charAt(pos);
                if (isCommand(ch)) {
                    command = ch;
                    commandPos = pos;
                    pos++;
                    if (ch == 'Z' || ch == 'z') {
                        // 闭合子路径并回到起点；之后必须出现新指令
                        path.closePath();
                        currentX = startX;
                        currentY = startY;
                        lastCommand = ch;
                        command = 0;
                        continue;
                    }
                } else if (command == 0) {
                    throw failure(pos, "出现坐标前缺少路径指令");
                }
                execute();
            }
        }

        /**
         * 执行一条指令的一组参数；隐式重复由外层循环重复调用本方法实现。
         */
        private void execute() {
            char executed = command;
            switch (executed) {
                case 'M' -> {
                    moveTo(nextNumber(), nextNumber(), false);
                    // M 之后的坐标对按 L 处理（相对写法同理）
                    command = 'L';
                }
                case 'm' -> {
                    moveTo(nextNumber(), nextNumber(), true);
                    command = 'l';
                }
                case 'L' -> lineTo(nextNumber(), nextNumber(), false);
                case 'l' -> lineTo(nextNumber(), nextNumber(), true);
                case 'H' -> lineTo(nextNumber(), currentY, false);
                case 'h' -> lineTo(currentX + nextNumber(), currentY, false);
                case 'V' -> lineTo(currentX, nextNumber(), false);
                case 'v' -> lineTo(currentX, currentY + nextNumber(), false);
                case 'C' -> {
                    double c1x = nextNumber();
                    double c1y = nextNumber();
                    double c2x = nextNumber();
                    double c2y = nextNumber();
                    double ex = nextNumber();
                    double ey = nextNumber();
                    curveTo(c1x, c1y, c2x, c2y, ex, ey, false);
                }
                case 'c' -> {
                    double c1x = nextNumber();
                    double c1y = nextNumber();
                    double c2x = nextNumber();
                    double c2y = nextNumber();
                    double ex = nextNumber();
                    double ey = nextNumber();
                    curveTo(c1x, c1y, c2x, c2y, ex, ey, true);
                }
                case 'S' -> smoothCubicTo(nextNumber(), nextNumber(), nextNumber(), nextNumber(), false);
                case 's' -> smoothCubicTo(nextNumber(), nextNumber(), nextNumber(), nextNumber(), true);
                case 'Q' -> {
                    double qx = nextNumber();
                    double qy = nextNumber();
                    double ex = nextNumber();
                    double ey = nextNumber();
                    quadTo(qx, qy, ex, ey, false);
                }
                case 'q' -> {
                    double qx = nextNumber();
                    double qy = nextNumber();
                    double ex = nextNumber();
                    double ey = nextNumber();
                    quadTo(qx, qy, ex, ey, true);
                }
                case 'T' -> smoothQuadTo(nextNumber(), nextNumber(), false);
                case 't' -> smoothQuadTo(nextNumber(), nextNumber(), true);
                case 'A' -> {
                    double radiusX = nextNumber();
                    double radiusY = nextNumber();
                    double rotation = nextNumber();
                    boolean largeArc = nextFlag();
                    boolean sweepFlag = nextFlag();
                    arcTo(radiusX, radiusY, rotation, largeArc, sweepFlag, nextNumber(), nextNumber());
                }
                case 'a' -> {
                    double radiusX = nextNumber();
                    double radiusY = nextNumber();
                    double rotation = nextNumber();
                    boolean largeArc = nextFlag();
                    boolean sweepFlag = nextFlag();
                    double ex = nextNumber();
                    double ey = nextNumber();
                    // 相对写法：目标点按当前笔位置偏移
                    arcTo(radiusX, radiusY, rotation, largeArc, sweepFlag, currentX + ex, currentY + ey);
                }
                default -> throw failure(pos, "不支持的路径指令");
            }
            lastCommand = executed;
        }

        /**
         * 移动到新的子路径起点。
         *
         * @param x        目标 x
         * @param y        目标 y
         * @param relative 是否为相对坐标
         */
        private void moveTo(double x, double y, boolean relative) {
            double nx = relative ? currentX + x : x;
            double ny = relative ? currentY + y : y;
            path.moveTo(nx, ny);
            currentX = nx;
            currentY = ny;
            startX = nx;
            startY = ny;
        }

        /**
         * 追加一段直线。
         *
         * @param x        目标 x
         * @param y        目标 y
         * @param relative 是否为相对坐标
         */
        private void lineTo(double x, double y, boolean relative) {
            double nx = relative ? currentX + x : x;
            double ny = relative ? currentY + y : y;
            path.lineTo(nx, ny);
            currentX = nx;
            currentY = ny;
        }

        /**
         * 追加一段三次贝塞尔曲线（绝对坐标），并记录第二控制点供 S 反射。
         *
         * @param x1 第一控制点 x
         * @param y1 第一控制点 y
         * @param x2 第二控制点 x
         * @param y2 第二控制点 y
         * @param x  终点 x
         * @param y  终点 y
         */
        private void curveToAbsolute(double x1, double y1, double x2, double y2, double x, double y) {
            path.curveTo(x1, y1, x2, y2, x, y);
            cubicCtrlX = x2;
            cubicCtrlY = y2;
            currentX = x;
            currentY = y;
        }

        /**
         * 追加一段三次贝塞尔曲线；relative 为真时六个参数都相对当前笔位置。
         *
         * @param c1x      第一控制点 x
         * @param c1y      第一控制点 y
         * @param c2x      第二控制点 x
         * @param c2y      第二控制点 y
         * @param x        终点 x
         * @param y        终点 y
         * @param relative 是否为相对坐标
         */
        private void curveTo(double c1x, double c1y, double c2x, double c2y, double x, double y, boolean relative) {
            if (relative) {
                double ox = currentX;
                double oy = currentY;
                curveToAbsolute(ox + c1x, oy + c1y, ox + c2x, oy + c2y, ox + x, oy + y);
            } else {
                curveToAbsolute(c1x, c1y, c2x, c2y, x, y);
            }
        }

        /**
         * 追加一段二次贝塞尔曲线（绝对坐标），并记录控制点供 T 反射。
         *
         * @param ctrlX 控制点 x
         * @param ctrlY 控制点 y
         * @param x     终点 x
         * @param y     终点 y
         */
        private void quadToAbsolute(double ctrlX, double ctrlY, double x, double y) {
            path.quadTo(ctrlX, ctrlY, x, y);
            quadCtrlX = ctrlX;
            quadCtrlY = ctrlY;
            currentX = x;
            currentY = y;
        }

        /**
         * 追加一段二次贝塞尔曲线；relative 为真时四个参数都相对当前笔位置。
         *
         * @param qx       控制点 x
         * @param qy       控制点 y
         * @param x        终点 x
         * @param y        终点 y
         * @param relative 是否为相对坐标
         */
        private void quadTo(double qx, double qy, double x, double y, boolean relative) {
            if (relative) {
                double ox = currentX;
                double oy = currentY;
                quadToAbsolute(ox + qx, oy + qy, ox + x, oy + y);
            } else {
                quadToAbsolute(qx, qy, x, y);
            }
        }

        /**
         * 追加平滑三次贝塞尔曲线：上一条为 C 或 S 时第一控制点取对称点，否则取当前笔位置。
         *
         * @param c2x      第二控制点 x
         * @param c2y      第二控制点 y
         * @param x        终点 x
         * @param y        终点 y
         * @param relative 是否为相对坐标
         */
        private void smoothCubicTo(double c2x, double c2y, double x, double y, boolean relative) {
            double ox = relative ? currentX : 0.0;
            double oy = relative ? currentY : 0.0;
            double x1 = currentX;
            double y1 = currentY;
            if (lastCommand == 'C' || lastCommand == 'c' || lastCommand == 'S' || lastCommand == 's') {
                x1 = 2 * currentX - cubicCtrlX;
                y1 = 2 * currentY - cubicCtrlY;
            }
            curveToAbsolute(x1, y1, ox + c2x, oy + c2y, ox + x, oy + y);
        }

        /**
         * 追加平滑二次贝塞尔曲线：上一条为 Q 或 T 时控制点取对称点，否则取当前笔位置。
         *
         * @param x        终点 x
         * @param y        终点 y
         * @param relative 是否为相对坐标
         */
        private void smoothQuadTo(double x, double y, boolean relative) {
            double ox = relative ? currentX : 0.0;
            double oy = relative ? currentY : 0.0;
            double ctrlX = currentX;
            double ctrlY = currentY;
            if (lastCommand == 'Q' || lastCommand == 'q' || lastCommand == 'T' || lastCommand == 't') {
                ctrlX = 2 * currentX - quadCtrlX;
                ctrlY = 2 * currentY - quadCtrlY;
            }
            quadToAbsolute(ctrlX, ctrlY, ox + x, oy + y);
        }

        /**
         * 追加一段椭圆弧。
         *
         * <p>先按 SVG 规范做 endpoint 到 center 参数化：把两端点变换到未旋转的椭圆坐标系，
         * 解出圆心、起始角与扫过角；再按每段不超过 90 度切分，用三次贝塞尔曲线拟合。</p>
         *
         * @param rx        椭圆 x 半径
         * @param ry        椭圆 y 半径
         * @param rotation  椭圆 x 轴相对水平方向的旋转角（度）
         * @param largeArc  是否走大于 180 度的那一段
         * @param sweepFlag 是否沿角度增大方向绘制
         * @param targetX   终点 x（绝对坐标）
         * @param targetY   终点 y（绝对坐标）
         */
        private void arcTo(double rx, double ry, double rotation, boolean largeArc, boolean sweepFlag,
                           double targetX, double targetY) {
            double x1 = currentX;
            double y1 = currentY;
            if (rx == 0.0 || ry == 0.0) {
                // 半径为 0 时按规范退化为直线
                lineTo(targetX, targetY, false);
                return;
            }
            if (x1 == targetX && y1 == targetY) {
                // 起终点重合：按规范直接忽略该弧段
                return;
            }
            double radiusX = Math.abs(rx);
            double radiusY = Math.abs(ry);
            double phi = Math.toRadians(rotation % 360.0);
            double cosPhi = Math.cos(phi);
            double sinPhi = Math.sin(phi);

            // 半弦向量变换到未旋转的椭圆坐标系
            double dx2 = (x1 - targetX) / 2.0;
            double dy2 = (y1 - targetY) / 2.0;
            double x1p = cosPhi * dx2 + sinPhi * dy2;
            double y1p = -sinPhi * dx2 + cosPhi * dy2;

            // 半径不足以连接两端点时按规范等比放大
            double lambda = x1p * x1p / (radiusX * radiusX) + y1p * y1p / (radiusY * radiusY);
            if (lambda > 1.0) {
                double scale = Math.sqrt(lambda);
                radiusX *= scale;
                radiusY *= scale;
            }

            // 由端点与半径求圆心（未旋转坐标系）
            double rxSq = radiusX * radiusX;
            double rySq = radiusY * radiusY;
            double numerator = rxSq * rySq - rxSq * y1p * y1p - rySq * x1p * x1p;
            double denominator = rxSq * y1p * y1p + rySq * x1p * x1p;
            double factor = (largeArc == sweepFlag ? -1.0 : 1.0)
                    * Math.sqrt(Math.max(0.0, numerator / denominator));
            double cxp = factor * radiusX * y1p / radiusY;
            double cyp = -factor * radiusY * x1p / radiusX;
            double centerX = cosPhi * cxp - sinPhi * cyp + (x1 + targetX) / 2.0;
            double centerY = sinPhi * cxp + cosPhi * cyp + (y1 + targetY) / 2.0;

            // 起始角与扫过角
            double startAngle = Math.atan2((y1p - cyp) / radiusY, (x1p - cxp) / radiusX);
            double sweepAngle = Math.atan2((-y1p - cyp) / radiusY, (-x1p - cxp) / radiusX) - startAngle;
            if (!sweepFlag && sweepAngle > 0.0) {
                sweepAngle -= FULL_TURN;
            } else if (sweepFlag && sweepAngle < 0.0) {
                sweepAngle += FULL_TURN;
            }

            // 分段拟合，保证每段圆心角不超过 90 度
            int segments = Math.max(1, (int) Math.ceil(Math.abs(sweepAngle) / MAX_ARC_SWEEP));
            double step = sweepAngle / segments;
            double angle = startAngle;
            for (int i = 0; i < segments; i++) {
                double nextAngle = angle + step;
                appendArcSegment(centerX, centerY, radiusX, radiusY, cosPhi, sinPhi, angle, nextAngle);
                angle = nextAngle;
            }
            currentX = targetX;
            currentY = targetY;
        }

        /**
         * 用一段三次贝塞尔曲线逼近椭圆弧的起止角区间。
         *
         * @param centerX    圆心 x
         * @param centerY    圆心 y
         * @param radiusX    椭圆 x 半径
         * @param radiusY    椭圆 y 半径
         * @param cosPhi     旋转角余弦
         * @param sinPhi     旋转角正弦
         * @param startAngle 区间起始角
         * @param endAngle   区间结束角
         */
        private void appendArcSegment(double centerX, double centerY, double radiusX, double radiusY,
                                      double cosPhi, double sinPhi, double startAngle, double endAngle) {
            // 三次贝塞尔控制点系数：4/3 乘以 tan（圆心角/4）
            double alpha = ARC_CONTROL_FACTOR * Math.tan((endAngle - startAngle) / 4.0);
            double cos1 = Math.cos(startAngle);
            double sin1 = Math.sin(startAngle);
            double cos2 = Math.cos(endAngle);
            double sin2 = Math.sin(endAngle);
            // 起点与终点：椭圆参数方程再叠加旋转角
            double px1 = centerX + radiusX * cos1 * cosPhi - radiusY * sin1 * sinPhi;
            double py1 = centerY + radiusX * cos1 * sinPhi + radiusY * sin1 * cosPhi;
            double px2 = centerX + radiusX * cos2 * cosPhi - radiusY * sin2 * sinPhi;
            double py2 = centerY + radiusX * cos2 * sinPhi + radiusY * sin2 * cosPhi;
            // 参数方程对角度的导数，用于求控制点
            double dx1 = -radiusX * sin1 * cosPhi - radiusY * cos1 * sinPhi;
            double dy1 = -radiusX * sin1 * sinPhi + radiusY * cos1 * cosPhi;
            double dx2 = -radiusX * sin2 * cosPhi - radiusY * cos2 * sinPhi;
            double dy2 = -radiusX * sin2 * sinPhi + radiusY * cos2 * cosPhi;
            curveToAbsolute(px1 + alpha * dx1, py1 + alpha * dy1, px2 - alpha * dx2, py2 - alpha * dy2, px2, py2);
        }

        /**
         * 是否为合法的路径指令字符。
         *
         * @param ch 待判定的字符
         * @return 属于 M L H V C S Q T A Z 之一（区分大小写）时为 true
         */
        private static boolean isCommand(char ch) {
            return "MmLlHhVvCcSsQqTtAaZz".indexOf(ch) >= 0;
        }

        /**
         * 跳过空白与逗号分隔符。
         */
        private void skipSeparators() {
            while (pos < length) {
                char ch = data.charAt(pos);
                if (ch == ',' || Character.isWhitespace(ch)) {
                    pos++;
                } else {
                    return;
                }
            }
        }

        /**
         * 读取一个数值，支持正负号、省略整数位的小数、相邻负数与指数写法。
         *
         * @return 读到的数值
         */
        private double nextNumber() {
            skipSeparators();
            int begin = pos;
            if (pos < length) {
                char sign = data.charAt(pos);
                if (sign == '+' || sign == '-') {
                    pos++;
                }
            }
            boolean hasDigit = false;
            boolean hasDot = false;
            while (pos < length) {
                char ch = data.charAt(pos);
                if (ch >= '0' && ch <= '9') {
                    hasDigit = true;
                    pos++;
                } else if (ch == '.' && !hasDot) {
                    hasDot = true;
                    pos++;
                } else {
                    break;
                }
            }
            if (!hasDigit) {
                throw failure(begin, "缺少数值参数");
            }
            // 指数部分仅在完整合法时并入，避免把后续指令误当成指数
            if (pos < length) {
                char exp = data.charAt(pos);
                if (exp == 'e' || exp == 'E') {
                    int probe = pos + 1;
                    if (probe < length && (data.charAt(probe) == '+' || data.charAt(probe) == '-')) {
                        probe++;
                    }
                    int digitStart = probe;
                    while (probe < length && data.charAt(probe) >= '0' && data.charAt(probe) <= '9') {
                        probe++;
                    }
                    if (probe > digitStart) {
                        pos = probe;
                    }
                }
            }
            String text = data.substring(begin, pos);
            try {
                return Double.parseDouble(text);
            } catch (NumberFormatException ex) {
                throw failure(begin, "数值格式非法：" + text);
            }
        }

        /**
         * 读取弧线的大弧标志或扫描标志；规范限定其只能是单个 0 或 1。
         *
         * @return 标志为 1 时返回 true
         */
        private boolean nextFlag() {
            skipSeparators();
            if (pos >= length) {
                throw failure(pos, "缺少弧线标志参数");
            }
            char ch = data.charAt(pos);
            if (ch == '0') {
                pos++;
                return false;
            }
            if (ch == '1') {
                pos++;
                return true;
            }
            throw failure(pos, "弧线标志只能是 0 或 1，实际为：" + ch);
        }

        /**
         * 构造带指令与偏移信息的解析异常。
         *
         * @param at      出错偏移
         * @param message 具体原因
         * @return 待抛出的异常
         */
        private IllegalArgumentException failure(int at, String message) {
            String cmd = command == 0 ? "无" : String.valueOf(command);
            return new IllegalArgumentException("SVG 路径解析失败：指令 " + cmd
                    + "（起始偏移 " + commandPos + "），" + message
                    + "（出错偏移 " + at + "）");
        }
    }
}
