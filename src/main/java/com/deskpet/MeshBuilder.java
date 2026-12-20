package com.deskpet;

import java.util.ArrayDeque;

/**
 * 轻量网格构建器：提供椭球、胶囊、圆环、五角星等参数化图元，
 * 带刚体变换栈（平移 + 旋转），输出可直接送入软件光栅器的三角网格。
 *
 * <p>所有图元生成时自动校正绕序，保证外表面三角形在相机前为正面，
 * 便于渲染阶段做背面剔除。</p>
 */
final class MeshBuilder {

    private static final int MAX_TRIS = 48000;

    /** 每个三角形 3 个顶点 × (x,y,z) / (nx,ny,nz) / (r,g,b)。 */
    final float[] pos = new float[MAX_TRIS * 9];
    final float[] nrm = new float[MAX_TRIS * 9];
    final float[] col = new float[MAX_TRIS * 9];
    final float[] spec = new float[MAX_TRIS];
    final float[] shine = new float[MAX_TRIS];
    int tris;

    private final float[] cur = identity();
    private final ArrayDeque<float[]> stack = new ArrayDeque<float[]>();

    // 临时顶点缓冲：一个四边形/三角形在提交前先放进这里
    private final float[] tp = new float[12];
    private final float[] tn = new float[12];

    int triCount() {
        return tris;
    }

    void clear() {
        tris = 0;
        stack.clear();
        System.arraycopy(identity(), 0, cur, 0, 16);
    }

    // ---------------- 变换栈 ----------------

    void push() {
        stack.push(cur.clone());
    }

    void push(float tx, float ty, float tz, float rxDeg, float ryDeg, float rzDeg) {
        stack.push(cur.clone());
        float[] l = trs(tx, ty, tz, rxDeg, ryDeg, rzDeg);
        float[] out = new float[16];
        mul(cur, l, out);
        System.arraycopy(out, 0, cur, 0, 16);
    }

    /**
     * 绕任意枢轴 (px,py,pz) 旋转，再整体平移 (tx,ty,tz)。
     */
    void pushPivot(float px, float py, float pz, float rxDeg, float ryDeg, float rzDeg,
                   float tx, float ty, float tz) {
        stack.push(cur.clone());
        float[] rot = rotation(rxDeg, ryDeg, rzDeg);
        float[] l = identity();
        // T(t + p) * R * T(-p)
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) l[r * 4 + c] = rot[r * 4 + c];
            l[r * 4 + 3] = tx + px + rot[r * 4 + 0] * (-px) + rot[r * 4 + 1] * (-py) + rot[r * 4 + 2] * (-pz);
        }
        float[] out = new float[16];
        mul(cur, l, out);
        System.arraycopy(out, 0, cur, 0, 16);
    }

    void pop() {
        if (!stack.isEmpty()) {
            float[] prev = stack.pop();
            System.arraycopy(prev, 0, cur, 0, 16);
        }
    }

    // ---------------- 图元 ----------------

    void sphere(float cx, float cy, float cz, float r, int color, float sp, float sh, int lon, int lat) {
        ellipsoid(cx, cy, cz, r, r, r, color, sp, sh, lon, lat);
    }

    void ellipsoid(float cx, float cy, float cz, float rx, float ry, float rz,
                   int color, float sp, float sh, int lon, int lat) {
        float invRx = 1f / rx, invRy = 1f / ry, invRz = 1f / rz;
        for (int i = 0; i < lat; i++) {
            float a0 = -1.5707964f + (float) Math.PI * i / lat;
            float a1 = -1.5707964f + (float) Math.PI * (i + 1) / lat;
            float ca0 = (float) Math.cos(a0), sa0 = (float) Math.sin(a0);
            float ca1 = (float) Math.cos(a1), sa1 = (float) Math.sin(a1);
            for (int j = 0; j < lon; j++) {
                float b0 = 6.2831855f * j / lon;
                float b1 = 6.2831855f * (j + 1) / lon;
                float cb0 = (float) Math.cos(b0), sb0 = (float) Math.sin(b0);
                float cb1 = (float) Math.cos(b1), sb1 = (float) Math.sin(b1);

                // 四个角：p00(a0,b0) p10(a1,b0) p01(a0,b1) p11(a1,b1)
                setTemp(0, cx + rx * ca0 * cb0, cy + ry * sa0, cz + rz * ca0 * sb0,
                        ca0 * cb0 * invRx, sa0 * invRy, ca0 * sb0 * invRz);
                setTemp(1, cx + rx * ca1 * cb0, cy + ry * sa1, cz + rz * ca1 * sb0,
                        ca1 * cb0 * invRx, sa1 * invRy, ca1 * sb0 * invRz);
                setTemp(2, cx + rx * ca0 * cb1, cy + ry * sa0, cz + rz * ca0 * sb1,
                        ca0 * cb1 * invRx, sa0 * invRy, ca0 * sb1 * invRz);
                setTemp(3, cx + rx * ca1 * cb1, cy + ry * sa1, cz + rz * ca1 * sb1,
                        ca1 * cb1 * invRx, sa1 * invRy, ca1 * sb1 * invRz);

                emitTemp(0, 1, 2, color, sp, sh);
                emitTemp(1, 3, 2, color, sp, sh);
            }
        }
    }

    void capsule(float x1, float y1, float z1, float x2, float y2, float z2,
                 float r1, float r2, int color, float sp, float sh) {
        capsule(x1, y1, z1, x2, y2, z2, r1, r2, color, sp, sh, 10);
    }

    /** 锥形胶囊：两端半球 + 中间圆台，用来做耳朵、尾巴、手臂、嘴线。 */
    void capsule(float x1, float y1, float z1, float x2, float y2, float z2,
                 float r1, float r2, int color, float sp, float sh, int seg) {
        float dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-5f) return;
        dx /= len; dy /= len; dz /= len;
        float ux, uy, uz;
        if (Math.abs(dy) < 0.92f) {
            // u = normalize(d x up)
            ux = dz; uy = 0; uz = -dx;
        } else {
            // d 与 up 平行时用 x 轴做参考
            ux = 0; uy = -dz; uz = dy;
        }
        float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        // v = d x u
        float vx = dy * uz - dz * uy, vy = dz * ux - dx * uz, vz = dx * uy - dy * ux;

        final int cap = 2, body = 2;
        int total = 1 + cap + body + cap;
        float[] ss = new float[total];
        float[] rr = new float[total];
        float[] radN = new float[total]; // 法线径向分量
        float[] axN = new float[total];  // 法线沿 d 的分量
        int n = 0;
        ss[n] = -r1; rr[n] = 0; radN[n] = 0; axN[n] = -1; n++; // 起点极点，法线 = -d
        for (int k = 1; k <= cap; k++) {
            float t = (float) (Math.PI * 0.5 * k / cap);
            ss[n] = -r1 * (float) Math.cos(t);
            rr[n] = r1 * (float) Math.sin(t);
            radN[n] = (float) Math.sin(t);
            axN[n] = -(float) Math.cos(t);
            n++;
        }
        float slope = (r1 - r2) / len;
        float slopeLen = (float) Math.sqrt(1f + slope * slope);
        for (int k = 1; k <= body; k++) {
            float t = len * k / (body + 1f);
            ss[n] = t;
            rr[n] = r1 + (r2 - r1) * (t / len);
            radN[n] = 1f / slopeLen;
            axN[n] = slope / slopeLen;
            n++;
        }
        for (int k = 1; k <= cap; k++) {
            float t = (float) (Math.PI * 0.5 * k / cap);
            ss[n] = len + r2 * (float) Math.sin(t);
            rr[n] = r2 * (float) Math.cos(t);
            radN[n] = (float) Math.cos(t);
            axN[n] = (float) Math.sin(t);
            n++;
        }
        int rings = n;
        // 计算每个环每个角度的顶点，直接连成四边形
        float[][] px = new float[rings][seg], py = new float[rings][seg], pz = new float[rings][seg];
        float[][] nx = new float[rings][seg], ny = new float[rings][seg], nz = new float[rings][seg];
        for (int i = 0; i < rings; i++) {
            float s = ss[i], r = rr[i], rn = radN[i], an = axN[i];
            for (int j = 0; j < seg; j++) {
                float ph = 6.2831855f * j / seg;
                float cp = (float) Math.cos(ph), sph = (float) Math.sin(ph);
                float rx = ux * cp + vx * sph, ry = uy * cp + vy * sph, rz = uz * cp + vz * sph;
                px[i][j] = x1 + dx * s + rx * r;
                py[i][j] = y1 + dy * s + ry * r;
                pz[i][j] = z1 + dz * s + rz * r;
                nx[i][j] = rx * rn + dx * an;
                ny[i][j] = ry * rn + dy * an;
                nz[i][j] = rz * rn + dz * an;
            }
        }
        for (int i = 0; i < rings - 1; i++) {
            for (int j = 0; j < seg; j++) {
                int j2 = (j + 1) % seg;
                setTemp(0, px[i][j], py[i][j], pz[i][j], nx[i][j], ny[i][j], nz[i][j]);
                setTemp(1, px[i + 1][j], py[i + 1][j], pz[i + 1][j], nx[i + 1][j], ny[i + 1][j], nz[i + 1][j]);
                setTemp(2, px[i][j2], py[i][j2], pz[i][j2], nx[i][j2], ny[i][j2], nz[i][j2]);
                emitTemp(0, 1, 2, color, sp, sh);
                setTemp(3, px[i + 1][j2], py[i + 1][j2], pz[i + 1][j2], nx[i + 1][j2], ny[i + 1][j2], nz[i + 1][j2]);
                emitTemp(1, 3, 2, color, sp, sh);
            }
        }
    }

    /** 圆环：位于局部 XY 平面，再绕 X/Y/Z 旋转后平移到中心。用于眼镜、项圈。 */
    void torus(float cx, float cy, float cz, float R, float r,
               float rxDeg, float ryDeg, float rzDeg, int color, float sp, float sh, int major, int minor) {
        float[] rot = rotation(rxDeg, ryDeg, rzDeg);
        for (int i = 0; i < major; i++) {
            float u0 = 6.2831855f * i / major, u1 = 6.2831855f * (i + 1) / major;
            for (int j = 0; j < minor; j++) {
                float v0 = 6.2831855f * j / minor, v1 = 6.2831855f * (j + 1) / minor;
                setTemp(0, 0, 0, 0, 0, 0, 0); // placeholder
                setTorusTemp(0, rot, cx, cy, cz, R, r, u0, v0);
                setTorusTemp(1, rot, cx, cy, cz, R, r, u1, v0);
                setTorusTemp(2, rot, cx, cy, cz, R, r, u0, v1);
                setTorusTemp(3, rot, cx, cy, cz, R, r, u1, v1);
                emitTemp(0, 1, 2, color, sp, sh);
                emitTemp(1, 3, 2, color, sp, sh);
            }
        }
    }

    /** 五角星/四角星柱体：局部 XY 平面，厚度沿 Z，再旋转平移。 */
    void star(float cx, float cy, float cz, float rOuter, float rInner, float halfThick,
              int points, float rxDeg, float ryDeg, float rzDeg, int color, float sp, float sh) {
        float[] rot = rotation(rxDeg, ryDeg, rzDeg);
        int n = points * 2;
        float[] vx = new float[n], vy = new float[n];
        for (int i = 0; i < n; i++) {
            float rr = (i % 2 == 0) ? rOuter : rInner;
            float a = 1.5707964f + (float) Math.PI * i / points;
            vx[i] = (float) Math.cos(a) * rr;
            vy[i] = (float) Math.sin(a) * rr;
        }
        // 正面：中心 + 相邻两点
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            setRotTemp(0, rot, cx, cy, cz, 0, 0, halfThick, 0, 0, 1);
            setRotTemp(1, rot, cx, cy, cz, vx[i], vy[i], halfThick, 0, 0, 1);
            setRotTemp(2, rot, cx, cy, cz, vx[j], vy[j], halfThick, 0, 0, 1);
            emitTemp(0, 1, 2, color, sp, sh);
            // 背面
            setRotTemp(0, rot, cx, cy, cz, 0, 0, -halfThick, 0, 0, -1);
            setRotTemp(1, rot, cx, cy, cz, vx[j], vy[j], -halfThick, 0, 0, -1);
            setRotTemp(2, rot, cx, cy, cz, vx[i], vy[i], -halfThick, 0, 0, -1);
            emitTemp(0, 1, 2, color, sp, sh);
        }
        // 侧面
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            float ex = vx[j] - vx[i], ey = vy[j] - vy[i];
            float nx = ey, ny = -ex;
            float mx = (vx[i] + vx[j]) * 0.5f, my = (vy[i] + vy[j]) * 0.5f;
            if (nx * mx + ny * my < 0) { nx = -nx; ny = -ny; }
            float nl = (float) Math.sqrt(nx * nx + ny * ny);
            if (nl < 1e-6f) { nx = 0; ny = 1; nl = 1; }
            nx /= nl; ny /= nl;
            setRotTemp(0, rot, cx, cy, cz, vx[i], vy[i], halfThick, nx, ny, 0);
            setRotTemp(1, rot, cx, cy, cz, vx[j], vy[j], halfThick, nx, ny, 0);
            setRotTemp(2, rot, cx, cy, cz, vx[i], vy[i], -halfThick, nx, ny, 0);
            emitTemp(0, 1, 2, color, sp, sh);
            setRotTemp(3, rot, cx, cy, cz, vx[j], vy[j], -halfThick, nx, ny, 0);
            emitTemp(1, 3, 2, color, sp, sh);
        }
    }

    /** 方盒，用于键盘按键、小道具。 */
    void box(float cx, float cy, float cz, float hx, float hy, float hz, int color, float sp, float sh) {
        float[] h = {hx, hy, hz};
        float[] c = {cx, cy, cz};
        for (int axis = 0; axis < 3; axis++) {
            for (int sign = -1; sign <= 1; sign += 2) {
                int a1 = (axis + 1) % 3;
                int a2 = (axis + 2) % 3;
                float nx = 0, ny = 0, nz = 0;
                if (axis == 0) nx = sign; else if (axis == 1) ny = sign; else nz = sign;
                for (int k = 0; k < 4; k++) {
                    float s1 = (k == 1 || k == 3) ? 1 : -1;
                    float s2 = (k >= 2) ? 1 : -1;
                    float[] p = {c[0], c[1], c[2]};
                    p[axis] += sign * h[axis];
                    p[a1] += s1 * h[a1];
                    p[a2] += s2 * h[a2];
                    setTemp(k, p[0], p[1], p[2], nx, ny, nz);
                }
                emitTemp(0, 1, 2, color, sp, sh);
                emitTemp(1, 3, 2, color, sp, sh);
            }
        }
    }

    // ---------------- 内部工具 ----------------

    private void setTemp(int k, float x, float y, float z, float nx, float ny, float nz) {
        tp[k * 3] = x; tp[k * 3 + 1] = y; tp[k * 3 + 2] = z;
        tn[k * 3] = nx; tn[k * 3 + 1] = ny; tn[k * 3 + 2] = nz;
    }

    private void setTorusTemp(int k, float[] rot, float cx, float cy, float cz, float R, float r,
                              float u, float v) {
        float cu = (float) Math.cos(u), su = (float) Math.sin(u);
        float cv = (float) Math.cos(v), sv = (float) Math.sin(v);
        float rr = R + r * cv;
        float x = rr * cu, y = rr * su, z = r * sv;
        float nx = cv * cu, ny = cv * su, nz = sv;
        setRotTemp(k, rot, cx, cy, cz, x, y, z, nx, ny, nz);
    }

    private void setRotTemp(int k, float[] rot, float cx, float cy, float cz,
                            float x, float y, float z, float nx, float ny, float nz) {
        tp[k * 3] = cx + rot[0] * x + rot[1] * y + rot[2] * z;
        tp[k * 3 + 1] = cy + rot[4] * x + rot[5] * y + rot[6] * z;
        tp[k * 3 + 2] = cz + rot[8] * x + rot[9] * y + rot[10] * z;
        tn[k * 3] = rot[0] * nx + rot[1] * ny + rot[2] * nz;
        tn[k * 3 + 1] = rot[4] * nx + rot[5] * ny + rot[6] * nz;
        tn[k * 3 + 2] = rot[8] * nx + rot[9] * ny + rot[10] * nz;
    }

    private void emitTemp(int a, int b, int c, int color, float sp, float sh) {
        float ax = tp[a * 3], ay = tp[a * 3 + 1], az = tp[a * 3 + 2];
        float bx = tp[b * 3], by = tp[b * 3 + 1], bz = tp[b * 3 + 2];
        float cx = tp[c * 3], cy = tp[c * 3 + 1], cz = tp[c * 3 + 2];
        float gx = (by - ay) * (cz - az) - (bz - az) * (cy - ay);
        float gy = (bz - az) * (cx - ax) - (bx - ax) * (cz - az);
        float gz = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
        float gl = gx * gx + gy * gy + gz * gz;
        if (gl < 1e-14f) return;
        float avx = tn[a * 3] + tn[b * 3] + tn[c * 3];
        float avy = tn[a * 3 + 1] + tn[b * 3 + 1] + tn[c * 3 + 1];
        float avz = tn[a * 3 + 2] + tn[b * 3 + 2] + tn[c * 3 + 2];
        if (gx * avx + gy * avy + gz * avz < 0) {
            int tmp = b; b = c; c = tmp;
        }
        if (tris >= MAX_TRIS) return;
        int vi = tris * 9;
        int[] idx = {a, b, c};
        for (int k = 0; k < 3; k++) {
            int q = idx[k] * 3;
            float x = tp[q], y = tp[q + 1], z = tp[q + 2];
            float nx = tn[q], ny = tn[q + 1], nz = tn[q + 2];
            float ox = cur[0] * x + cur[1] * y + cur[2] * z + cur[3];
            float oy = cur[4] * x + cur[5] * y + cur[6] * z + cur[7];
            float oz = cur[8] * x + cur[9] * y + cur[10] * z + cur[11];
            float mx = cur[0] * nx + cur[1] * ny + cur[2] * nz;
            float my = cur[4] * nx + cur[5] * ny + cur[6] * nz;
            float mz = cur[8] * nx + cur[9] * ny + cur[10] * nz;
            float ml = (float) Math.sqrt(mx * mx + my * my + mz * mz);
            if (ml < 1e-8f) { ml = 1f; }
            pos[vi + k * 3] = ox; pos[vi + k * 3 + 1] = oy; pos[vi + k * 3 + 2] = oz;
            nrm[vi + k * 3] = mx / ml; nrm[vi + k * 3 + 1] = my / ml; nrm[vi + k * 3 + 2] = mz / ml;
            col[vi + k * 3] = ((color >> 16) & 255) / 255f;
            col[vi + k * 3 + 1] = ((color >> 8) & 255) / 255f;
            col[vi + k * 3 + 2] = (color & 255) / 255f;
        }
        spec[tris] = sp;
        shine[tris] = sh;
        tris++;
    }

    static float[] identity() {
        float[] m = new float[16];
        m[0] = m[5] = m[10] = m[15] = 1f;
        return m;
    }

    static float[] rotation(float rxDeg, float ryDeg, float rzDeg) {
        // R = Rz * Ry * Rx
        double rx = Math.toRadians(rxDeg), ry = Math.toRadians(ryDeg), rz = Math.toRadians(rzDeg);
        float cx = (float) Math.cos(rx), sx = (float) Math.sin(rx);
        float cy = (float) Math.cos(ry), sy = (float) Math.sin(ry);
        float cz = (float) Math.cos(rz), sz = (float) Math.sin(rz);
        float[] m = identity();
        // Rx
        float[] x = identity();
        x[5] = cx; x[6] = -sx; x[9] = sx; x[10] = cx;
        // Ry
        float[] y = identity();
        y[0] = cy; y[2] = sy; y[8] = -sy; y[10] = cy;
        // Rz
        float[] z = identity();
        z[0] = cz; z[1] = -sz; z[4] = sz; z[5] = cz;
        float[] t = new float[16];
        mul(y, x, t);
        mul(z, t, m);
        return m;
    }

    static float[] trs(float tx, float ty, float tz, float rxDeg, float ryDeg, float rzDeg) {
        float[] m = rotation(rxDeg, ryDeg, rzDeg);
        m[3] = tx; m[7] = ty; m[11] = tz;
        return m;
    }

    static void mul(float[] a, float[] b, float[] out) {
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 4; c++) {
                out[r * 4 + c] = a[r * 4] * b[c] + a[r * 4 + 1] * b[4 + c]
                        + a[r * 4 + 2] * b[8 + c] + a[r * 4 + 3] * b[12 + c];
            }
        }
    }
}
