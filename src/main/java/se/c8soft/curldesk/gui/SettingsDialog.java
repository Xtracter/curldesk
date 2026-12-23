package se.c8soft.curldesk.gui;

import net.miginfocom.swing.MigLayout;
import se.c8soft.curldesk.core.CurlLocator;
import se.c8soft.curldesk.core.CurlProbe;
import javax.swing.*;
import java.awt.*;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;
import java.util.prefs.BackingStoreException;

public final class SettingsDialog extends JDialog {
    private static final long serialVersionUID=1L;
    private final JRadioButton automatic=new JRadioButton("Use curl from PATH");
    private final JRadioButton manual=new JRadioButton("Use a specific executable");
    private final JTextField path=new JTextField(42);
    private final JButton browse=new JButton("Browse…"), test=new JButton("Test curl"), save=new JButton("Save"), cancel=new JButton("Cancel");
    private final JTextArea output=new JTextArea(7,55);
    private final String override=CurlLocator.override();
    private boolean testing;

    public SettingsDialog(Frame owner) {
        super(owner,"CurlDesk Settings",true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JPanel panel=new JPanel(new MigLayout("insets 16,fill,wrap 2","[grow,fill][]","[][][][][grow,fill][]"));
        setContentPane(panel);
        var label=new JLabel("Curl executable");
        label.setFont(label.getFont().deriveFont(Font.BOLD,15f));
        panel.add(label,"span");
        ButtonGroup group=new ButtonGroup();
        group.add(automatic); group.add(manual);
        panel.add(automatic,"span");
        panel.add(manual,"span");
        panel.add(path,"growx"); panel.add(browse);
        output.setEditable(false);
        output.setFont(new Font(Font.MONOSPACED,Font.PLAIN,12));
        output.setLineWrap(true); output.setWrapStyleWord(true);
        panel.add(new JScrollPane(output),"span,grow,push");
        JPanel buttons=new JPanel(new MigLayout("insets 0,fill","[][grow][][]"));
        buttons.add(test); buttons.add(new JLabel(""),"growx"); buttons.add(cancel); buttons.add(save);
        panel.add(buttons,"span,growx");

        String stored=CurlLocator.savedExecutable();
        path.setText(stored);
        automatic.setSelected(stored.isBlank()); manual.setSelected(!stored.isBlank());
        output.setText("Select a trusted curl installation. Test displays its version and features.\n"
                +"Changes take effect on the next request.");
        if (!override.isBlank()) {
            manual.setSelected(true); path.setText(override);
            output.setText("Active JVM override (-Dcurldesk.curl): "+override+
                    "\nRemove the JVM option and restart to edit the saved preference.");
            cancel.setText("Close");
        }
        automatic.addActionListener(e -> changed());
        manual.addActionListener(e -> changed());
        browse.addActionListener(e -> choose());
        test.addActionListener(e -> test());
        save.addActionListener(e -> save());
        cancel.addActionListener(e -> dispose());
        getRootPane().setDefaultButton(save);
        updateControls();
        pack(); setMinimumSize(getSize()); setLocationRelativeTo(owner);
    }

    private void changed() {
        output.setText("Click Test curl to check the selected installation.");
        updateControls();
    }
    private void updateControls() {
        boolean editable=override.isBlank() && !testing;
        automatic.setEnabled(editable); manual.setEnabled(editable);
        path.setEnabled(editable && manual.isSelected()); browse.setEnabled(path.isEnabled());
        save.setEnabled(editable); test.setEnabled(!testing);
    }
    private String selectedExecutable() {
        if (!override.isBlank()) return override;
        if (automatic.isSelected()) return CurlLocator.defaultExecutable();
        return CurlLocator.validatePath(path.getText());
    }
    private void choose() {
        JFileChooser fc=new JFileChooser();
        try { if(!path.getText().isBlank()) fc.setSelectedFile(Path.of(path.getText()).toFile()); }
        catch (RuntimeException ignored) {}
        if(fc.showOpenDialog(this)==JFileChooser.APPROVE_OPTION) {
            path.setText(fc.getSelectedFile().getAbsolutePath()); changed();
        }
    }
    private void test() {
        final String executable;
        try { executable=selectedExecutable(); }
        catch(IllegalArgumentException ex) { output.setText(ex.getMessage()); return; }
        testing=true; updateControls(); output.setText("Checking curl version…");
        new SwingWorker<CurlProbe.Result,Void>() {
            @Override protected CurlProbe.Result doInBackground() throws Exception { return CurlProbe.check(executable); }
            @Override protected void done() {
                try {
                    var r=get();
                    output.setText((r.success()?"SUCCESS\n":"FAILED\n")+r.message());
                    output.setCaretPosition(0);
                } catch(InterruptedException ex) {
                    Thread.currentThread().interrupt(); output.setText("Version check interrupted.");
                } catch(ExecutionException ex) {
                    output.setText("Could not start curl. Check the executable, permissions and dependencies.");
                } finally { testing=false; updateControls(); }
            }
        }.execute();
    }
    private void save() {
        try {
            CurlLocator.saveExecutable(automatic.isSelected()?"":selectedExecutable());
            dispose();
        } catch(IllegalArgumentException ex) {
            output.setText(ex.getMessage());
        } catch(BackingStoreException | SecurityException ex) {
            output.setText("Could not save your preference. Check user settings permissions.");
        }
    }
}
