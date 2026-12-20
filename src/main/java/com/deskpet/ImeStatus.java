package com.deskpet;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.DWORDByReference;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinDef.LPARAM;
import com.sun.jna.platform.win32.WinDef.LRESULT;
import com.sun.jna.platform.win32.WinDef.WPARAM;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;

/**
 * 读取当前前台窗口的输入法开合状态：中文（中）还是英文（英）。
 * 通过 ImmGetDefaultIMEWnd + WM_IME_CONTROL / IMC_GETOPENSTATUS 查询，
 * 只读不改，不涉及任何输入内容。非 Windows 或查询失败时返回 UNKNOWN，界面会退化显示“—”。
 */
public final class ImeStatus {

    /** 当前输入法处于中文（或其它本地语言）输入状态。 */
    public static final int CHINESE = 1;
    /** 当前输入法处于英文 / 半角状态，或者前台窗口没有输入法。 */
    public static final int ENGLISH = 0;
    /** 无法判断。 */
    public static final int UNKNOWN = -1;
    /** 前台窗口属于本程序自己，调用方应沿用上一次的状态，避免点击桌宠时闪烁。 */
    public static final int SELF = -2;

    private static final int WM_IME_CONTROL = 0x0283;
    private static final int IMC_GETCONVERSIONMODE = 0x0001;
    private static final int IMC_GETOPENSTATUS = 0x0005;
    /** IME_CMODE_NATIVE：转换模式里的“本地语言（中文）”位。 */
    private static final int IME_CMODE_NATIVE = 0x0001;
    private static final int SMTO_ABORTIFHUNG = 0x0002;
    private static final int QUERY_TIMEOUT_MS = 40;

    /** imm32.dll 里只用到这一个函数，单独声明避免依赖完整的 JNA platform 映射。 */
    public interface Imm32 extends StdCallLibrary {
        Imm32 INSTANCE = Native.load("imm32", Imm32.class);

        HWND ImmGetDefaultIMEWnd(HWND hWnd);
    }

    private final boolean available;
    private final Imm32 imm32;

    public ImeStatus() {
        Imm32 loaded = null;
        boolean ok = false;
        if (TypingHook.isSupported()) {
            try {
                loaded = Imm32.INSTANCE;
                ok = loaded != null;
            } catch (Throwable ignore) {
            }
        }
        this.imm32 = loaded;
        this.available = ok;
    }

    public boolean isAvailable() {
        return available;
    }

    /** 查询一次当前输入法开合状态，可能返回 CHINESE / ENGLISH / UNKNOWN / SELF。 */
    public int query() {
        if (!available) return UNKNOWN;
        try {
            HWND fg = User32.INSTANCE.GetForegroundWindow();
            if (isEmpty(fg)) return UNKNOWN;

            IntByReference pid = new IntByReference();
            User32.INSTANCE.GetWindowThreadProcessId(fg, pid);
            if (pid.getValue() == Kernel32.INSTANCE.GetCurrentProcessId()) return SELF;

            HWND imeWnd = imm32.ImmGetDefaultIMEWnd(fg);
            if (isEmpty(imeWnd)) return ENGLISH;

            DWORDByReference result = new DWORDByReference();
            if (!queryIme(imeWnd, IMC_GETOPENSTATUS, result)) return UNKNOWN;
            if (result.getValue().longValue() == 0) return ENGLISH;

            // 输入法处于打开状态时，还要看转换模式：Shift 切到英文时输入法仍然“开着”，
            // 但 IME_CMODE_NATIVE 位会从 1 变成 0。查不到该模式时保守地按中文处理。
            DWORDByReference conv = new DWORDByReference();
            if (!queryIme(imeWnd, IMC_GETCONVERSIONMODE, conv)) return CHINESE;
            return (conv.getValue().longValue() & IME_CMODE_NATIVE) != 0 ? CHINESE : ENGLISH;
        } catch (Throwable ignore) {
            return UNKNOWN;
        }
    }

    private boolean queryIme(HWND imeWnd, int command, DWORDByReference out) {
        LRESULT sent = User32.INSTANCE.SendMessageTimeout(
                imeWnd, WM_IME_CONTROL, new WPARAM(command), new LPARAM(0),
                SMTO_ABORTIFHUNG, QUERY_TIMEOUT_MS, out);
        return sent != null;
    }

    private static boolean isEmpty(HWND hwnd) {
        if (hwnd == null) return true;
        Pointer p = hwnd.getPointer();
        return p == null || Pointer.nativeValue(p) == 0;
    }
}
