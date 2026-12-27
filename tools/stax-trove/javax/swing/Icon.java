package javax.swing;

import java.awt.Component;
import java.awt.Graphics;

/**
 * Stub javax.swing.Icon (tidak ada di Android) supaya kelas compiler yang
 * mengimplementasikan / mengembalikan Icon (DummyIconManager dan kawan-
 * kawan) bisa dimuat ART. Ikon tidak pernah digambar di jalur kompilasi.
 */
public interface Icon {
    void paintIcon(Component c, Graphics g, int x, int y);

    int getIconWidth();

    int getIconHeight();
}
