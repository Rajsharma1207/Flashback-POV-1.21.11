package dev.tatutoriku.flashbackpov;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.*;
import com.sun.jna.platform.win32.WinDef.*;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;
import dev.tatutoriku.flashbackpov.track.CursorShape;

/** Query only the calling game thread's cursor. No desktop capture or pointer manipulation. */
final class WindowsCursor {
    interface CursorApi extends StdCallLibrary {
        HICON GetCursor();
        HICON LoadCursorW(Pointer module, Pointer name);
        boolean DrawIconEx(HDC dc, int x, int y, HICON cursor, int w, int h, int step, Pointer brush, int flags);
    }
    interface GdiApi extends StdCallLibrary {
        boolean GdiFlush();
    }

    private static final CursorApi API = Native.load("user32", CursorApi.class);
    private static final GdiApi FLUSH = Native.load("gdi32", GdiApi.class);
    private static final GDI32 GDI = GDI32.INSTANCE;

    static long current(boolean overGame) {
        // When focus is elsewhere GetCursor can be stale (e.g. the launcher wait cursor).
        HICON icon = overGame ? API.GetCursor() : null;
        if (icon == null) icon = API.LoadCursorW(null, Pointer.createConstant(32512)); // IDC_ARROW
        return icon == null ? 0 : Pointer.nativeValue(icon.getPointer());
    }

    static CursorShape read(long handle) {
        if (handle == 0) return null;
        HICON icon = new HICON(new Pointer(handle));
        var info = new WinGDI.ICONINFO();
        if (!User32.INSTANCE.GetIconInfo(icon, info)) return null;
        try {
            var bitmap = new WinGDI.BITMAP();
            if (GDI.GetObject(info.hbmColor != null ? info.hbmColor : info.hbmMask,
                    bitmap.size(), bitmap.getPointer()) == 0) return null;
            bitmap.read();
            int w = bitmap.bmWidth.intValue();
            int h = bitmap.bmHeight.intValue() / (info.hbmColor != null ? 1 : 2);
            if (w < 1 || h < 1 || w > 256 || h > 256) return null;
            var dc = GDI.CreateCompatibleDC(null);
            if (dc == null) return null;
            try {
                var desc = new WinGDI.BITMAPINFO();
                desc.bmiHeader.biSize = desc.bmiHeader.size();
                desc.bmiHeader.biWidth = w;
                desc.bmiHeader.biHeight = -h;
                desc.bmiHeader.biPlanes = 1;
                desc.bmiHeader.biBitCount = 32;
                var bits = new PointerByReference();
                var dib = GDI.CreateDIBSection(dc, desc, 0, bits, null, 0);
                if (dib == null) return null;
                var old = GDI.SelectObject(dc, dib);
                try {
                    // Black and white mattes recover coverage for both alpha and legacy mask cursors.
                    int size = w * h * 4;
                    Pointer memory = bits.getValue();
                    memory.clear(size);
                    if (!API.DrawIconEx(dc, 0, 0, icon, w, h, 0, null, 3)) return null;
                    FLUSH.GdiFlush();
                    byte[] black = memory.getByteArray(0, size);
                    memory.setMemory(0, size, (byte)255);
                    if (!API.DrawIconEx(dc, 0, 0, icon, w, h, 0, null, 3)) return null;
                    FLUSH.GdiFlush();
                    byte[] white = memory.getByteArray(0, size);
                    for (int i = 0; i < size; i += 4) {
                        int alpha = 255 - (white[i+1] & 255) + (black[i+1] & 255);
                        byte blue = black[i];
                        black[i] = black[i+2];
                        black[i+2] = blue;
                        black[i+3] = (byte)Math.clamp(alpha, 0, 255);
                    }
                    return new CursorShape(w, h, info.xHotspot, info.yHotspot, black);
                } finally {
                    GDI.SelectObject(dc, old);
                    GDI.DeleteObject(dib);
                }
            } finally {
                GDI.DeleteDC(dc);
            }
        } finally {
            if (info.hbmColor != null) GDI.DeleteObject(info.hbmColor);
            if (info.hbmMask != null) GDI.DeleteObject(info.hbmMask);
        }
    }
}
