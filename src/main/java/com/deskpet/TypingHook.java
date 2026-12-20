package com.deskpet;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HMODULE;
import com.sun.jna.platform.win32.WinDef.LPARAM;
import com.sun.jna.platform.win32.WinDef.LRESULT;
import com.sun.jna.platform.win32.WinDef.WPARAM;
import com.sun.jna.platform.win32.WinUser;
import com.sun.jna.platform.win32.WinUser.HHOOK;
import com.sun.jna.platform.win32.WinUser.KBDLLHOOKSTRUCT;
import com.sun.jna.platform.win32.WinUser.LowLevelKeyboardProc;
import com.sun.jna.platform.win32.WinUser.MSG;

import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Windows 全局低级键盘钩子（WH_KEYBOARD_LL）。
 *
 * <p>只把“按下了哪个键”的即时事件交给监听器，用来让桌宠拍爪、在状态条上回显键帽，
 * 不缓存、不落盘、不还原输入内容。钩子回调永远放行按键（CallNextHookEx），不拦截、不注入。</p>
 */
public final class TypingHook {

    public interface Listener {
        /**
         * 在钩子线程被调用，实现方必须立刻返回（不要做耗时操作或直接操作 Swing）。
         *
         * @param vkCode   虚拟键码
         * @param label    用来显示在键帽上的短标签，例如 A / 空格 / 回车
         * @param nanoTime 按键时间（System.nanoTime），用于计算连击
         */
        void onKeyPressed(int vkCode, String label, long nanoTime);
    }

    private static final int WM_QUIT = 0x0012;

    private static volatile Listener listener;
    private static volatile HHOOK hook;
    private static volatile boolean running;
    private static volatile int hookThreadId;
    private static volatile String lastError = "";
    private static LowLevelKeyboardProc hookProc;
    private static Thread hookThread;

    private TypingHook() {
    }

    public static boolean isSupported() {
        String os = System.getProperty("os.name", "");
        return os.toLowerCase(Locale.ROOT).contains("windows");
    }

    public static boolean isRunning() {
        return running;
    }

    public static String lastError() {
        return lastError;
    }

    /** 安装钩子；重复调用会复用已运行的钩子。返回是否成功。 */
    public static synchronized boolean start(Listener l) {
        listener = l;
        if (running) return true;
        if (!isSupported()) {
            lastError = "仅支持 Windows";
            return false;
        }
        final CountDownLatch ready = new CountDownLatch(1);
        hookThread = new Thread(new Runnable() {
            @Override
            public void run() {
                runHookLoop(ready);
            }
        }, "typing-hook");
        hookThread.setDaemon(true);
        hookThread.start();
        try {
            if (!ready.await(3, TimeUnit.SECONDS)) {
                lastError = "键盘钩子启动超时";
                return false;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            lastError = "键盘钩子启动被中断";
            return false;
        }
        return running;
    }

    /** 卸载钩子（保留监听器引用没有意义，一并清空）。 */
    public static synchronized void stop() {
        listener = null;
        Thread t = hookThread;
        hookThread = null;
        int tid = hookThreadId;
        if (t != null && tid != 0) {
            try {
                User32.INSTANCE.PostThreadMessage(tid, WM_QUIT, new WPARAM(0), new LPARAM(0));
            } catch (Throwable ignore) {
            }
        }
        if (t != null && t != Thread.currentThread()) {
            try {
                t.join(600);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        // 兜底：消息循环没能退出时直接卸掉
        HHOOK h = hook;
        if (h != null) {
            try {
                User32.INSTANCE.UnhookWindowsHookEx(h);
            } catch (Throwable ignore) {
            }
            hook = null;
        }
        running = false;
        hookThreadId = 0;
    }

    private static void runHookLoop(CountDownLatch ready) {
        HHOOK installed = null;
        try {
            HMODULE module = Kernel32.INSTANCE.GetModuleHandle(null);
            hookThreadId = Kernel32.INSTANCE.GetCurrentThreadId();
            hookProc = new LowLevelKeyboardProc() {
                @Override
                public LRESULT callback(int nCode, WPARAM wParam, KBDLLHOOKSTRUCT info) {
                    try {
                        if (nCode >= 0 && info != null) {
                            int msg = wParam.intValue();
                            if (msg == WinUser.WM_KEYDOWN || msg == WinUser.WM_SYSKEYDOWN) {
                                int vk = info.vkCode;
                                String label = keyLabel(vk);
                                if (label != null) {
                                    Listener l = listener;
                                    if (l != null) {
                                        l.onKeyPressed(vk, label, System.nanoTime());
                                    }
                                }
                            }
                        }
                    } catch (Throwable ignore) {
                        // 回调里绝不能抛异常，否则会打断系统键盘消息链
                    }
                    HHOOK h = hook;
                    LPARAM lp = new LPARAM(Pointer.nativeValue(info == null ? Pointer.NULL : info.getPointer()));
                    return User32.INSTANCE.CallNextHookEx(h, nCode, wParam, lp);
                }
            };
            installed = User32.INSTANCE.SetWindowsHookEx(WinUser.WH_KEYBOARD_LL, hookProc, module, 0);
            if (installed == null) {
                lastError = "SetWindowsHookEx 失败，错误码 " + Native.getLastError();
                return;
            }
            hook = installed;
            running = true;
            lastError = "";
            ready.countDown();

            MSG msg = new MSG();
            while (true) {
                int r = User32.INSTANCE.GetMessage(msg, null, 0, 0);
                if (r == 0 || r == -1) break;
                User32.INSTANCE.TranslateMessage(msg);
                User32.INSTANCE.DispatchMessage(msg);
            }
        } catch (Throwable t) {
            lastError = String.valueOf(t);
        } finally {
            running = false;
            HHOOK h = hook;
            hook = null;
            if (h != null) {
                try {
                    User32.INSTANCE.UnhookWindowsHookEx(h);
                } catch (Throwable ignore) {
                }
            }
            hookThreadId = 0;
            ready.countDown();
        }
    }

    private static boolean isModifierOrLock(int vk) {
        switch (vk) {
            case 0x10: // Shift
            case 0x11: // Ctrl
            case 0x12: // Alt
            case 0x14: // CapsLock
            case 0x5B: // LWin
            case 0x5C: // RWin
            case 0x5D: // Apps
            case 0x90: // NumLock
            case 0x91: // ScrollLock
            case 0xA0:
            case 0xA1:
            case 0xA2:
            case 0xA3:
            case 0xA4:
            case 0xA5:
            case 0xE1: // 左 Shift 的额外键码
            case 0xE5: // 输入法热键占位
            case 0xFF:
                return true;
            default:
                return false;
        }
    }

    /**
     * 把虚拟键码转成键帽短标签；纯修饰键 / 锁定键返回 null（不计入打字统计）。
     */
    static String keyLabel(int vk) {
        if (vk >= 0x41 && vk <= 0x5A) return String.valueOf((char) vk); // A-Z
        if (vk >= 0x30 && vk <= 0x39) return String.valueOf((char) vk); // 0-9
        if (vk >= 0x60 && vk <= 0x69) return String.valueOf((char) ('0' + (vk - 0x60)));
        if (vk >= 0x70 && vk <= 0x87) return "F" + (vk - 0x6F);
        if (isModifierOrLock(vk)) return null;
        switch (vk) {
            case 0x08: return "退格";
            case 0x09: return "Tab";
            case 0x0D: return "回车";
            case 0x13: return "Pause";
            case 0x1B: return "Esc";
            case 0x20: return "空格";
            case 0x21: return "PgUp";
            case 0x22: return "PgDn";
            case 0x23: return "End";
            case 0x24: return "Home";
            case 0x25: return "←";
            case 0x26: return "↑";
            case 0x27: return "→";
            case 0x28: return "↓";
            case 0x2C: return "PrtSc";
            case 0x2D: return "Ins";
            case 0x2E: return "Del";
            case 0x6A: return "*";
            case 0x6B: return "+";
            case 0x6D: return "-";
            case 0x6E: return ".";
            case 0x6F: return "/";
            case 0xBA: return ";";
            case 0xBB: return "=";
            case 0xBC: return ",";
            case 0xBD: return "-";
            case 0xBE: return ".";
            case 0xBF: return "/";
            case 0xC0: return "`";
            case 0xDB: return "[";
            case 0xDC: return "\\";
            case 0xDD: return "]";
            case 0xDE: return "'";
            case 0xE2: return "<";
            default:
                return "键";
        }
    }
}
