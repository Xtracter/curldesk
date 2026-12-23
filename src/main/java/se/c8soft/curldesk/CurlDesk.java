package se.c8soft.curldesk;

import com.formdev.flatlaf.FlatLightLaf;
import se.c8soft.curldesk.gui.MainFrame;
import javax.swing.*;

public final class CurlDesk {
    private CurlDesk() {}
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            FlatLightLaf.setup();
            new MainFrame().setVisible(true);
        });
    }
}
