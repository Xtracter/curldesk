package se.c8soft.curldesk.gui;

import net.miginfocom.swing.MigLayout;
import org.fife.ui.rsyntaxtextarea.*;
import org.fife.ui.rtextarea.RTextScrollPane;
import se.c8soft.curldesk.core.*;
import se.c8soft.curldesk.model.*;
import se.c8soft.curldesk.storage.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ExecutionException;

public final class MainFrame extends JFrame {
    private static final long serialVersionUID = 1L;
    private final JComboBox<String> method = new JComboBox<>(new String[]{"GET","POST","PUT","PATCH","DELETE","HEAD","OPTIONS"});
    private final JTextField url = new JTextField("http://localhost:8080/");
    private final JTextArea headers = new JTextArea();
    private final RSyntaxTextArea requestBody = editor(true);
    private final JComboBox<String> bodyMode = new JComboBox<>(new String[]{"None","Text","File"});
    private final JComboBox<String> bodyType = new JComboBox<>(new String[]{"Plain text","JSON","XML","HTML"});
    private final JTextField bodyFile = new JTextField();
    private final JComboBox<CurlRequest.AuthType> auth = new JComboBox<>(CurlRequest.AuthType.values());
    private final JTextField user = new JTextField();
    private final JPasswordField secret = new JPasswordField();
    private final JCheckBox verify = new JCheckBox("Verify server certificate and hostname",true);
    private final JCheckBox redirects = new JCheckBox("Follow redirects (unauthenticated GET/HEAD only)");
    private final JTextField ca = new JTextField(), certificate = new JTextField(), key = new JTextField();
    private final JSpinner timeout = new JSpinner(new SpinnerNumberModel(30,1,600,1));
    private final JButton send = new JButton("Send"), cancel = new JButton("Cancel"), save = new JButton("Save body…");
    private final JButton clear = new JButton("Clear");
    private final JLabel status = new JLabel("Ready");
    private final JLabel detail = new JLabel("Native curl · HTTP / HTTPS");
    private final JProgressBar progress = new JProgressBar();
    private final RSyntaxTextArea responseEditor = editor(false);
    private final RSyntaxTextArea rawEditor = editor(false);
    private final JTextArea responseHeaders = new JTextArea();
    private final JTextArea diagnostics = new JTextArea();
    private final JTabbedPane responseTabs = new JTabbedPane();
    private Path sessionPath;
    private boolean sessionIncludesText;
    private final JButton openSession = new JButton("Open session…");
    private final JButton saveSession = new JButton("Save session");
    private Cancellation active;
    private CurlResponse last;
    private final CardLayout bodyCards = new CardLayout();
    private final JPanel bodyContent = new JPanel(bodyCards);

    public MainFrame() {
        super("CurlDesk 0.1.2");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(780,600));
        setSize(1100,820);
        setLocationRelativeTo(null);
        JPanel root = new JPanel(new MigLayout("insets 16, fill, wrap 1","[grow,fill]","[]8[]12[grow,fill]8[]"));
        setContentPane(root);
        JPanel top = new JPanel(new MigLayout("insets 0,fill","[][][grow][][][]"));
        JLabel title = new JLabel("CurlDesk"); title.setFont(title.getFont().deriveFont(Font.BOLD,24f));
        top.add(title); JLabel version = new JLabel("0.1.2"); version.setForeground(UIManager.getColor("Label.disabledForeground"));
        top.add(version); top.add(new JLabel(""),"growx"); top.add(openSession); top.add(saveSession); top.add(clear);
        root.add(top,"growx");
        JPanel request = new JPanel(new MigLayout("insets 0,fill","[112!][grow,fill][][]"));
        request.add(method); request.add(url); request.add(send); request.add(cancel);
        send.putClientProperty("JButton.buttonType","roundRect");
        send.setBackground(new Color(31,102,216)); send.setForeground(Color.WHITE);
        root.add(request,"growx");
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,requestPanel(),responsePanel());
        split.setResizeWeight(.43); split.setContinuousLayout(true); split.setBorder(null);
        root.add(split,"grow,push");
        JPanel foot = new JPanel(new MigLayout("insets 0,fill","[grow,fill][90!]"));
        foot.add(new JLabel("Auth passwords and tokens are not saved. Session files are plain text."));
        progress.setVisible(false); foot.add(progress,"growx");
        root.add(foot,"growx");
        send.addActionListener(e -> start()); url.addActionListener(e -> start());
        cancel.addActionListener(e -> { if(active != null) { active.cancel(); cancel.setEnabled(false); status.setText("Cancelling…"); } });
        save.addActionListener(e -> saveBody());
        clear.addActionListener(e -> newSession());
        openSession.addActionListener(e -> openSession());
        saveSession.addActionListener(e -> saveSession(false));
        setJMenuBar(sessionMenu());
        cancel.setEnabled(false); save.setEnabled(false);
        auth.addActionListener(e -> { secret.setText(""); changeAuth(); });
        changeAuth();
        bodyMode.addActionListener(e -> bodyCards.show(bodyContent,(String)bodyMode.getSelectedItem()));
        bodyType.addActionListener(e -> requestBody.setSyntaxEditingStyle(syntax((String)bodyType.getSelectedItem())));
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                if (active == null) dispose();
                else if (JOptionPane.showConfirmDialog(MainFrame.this,"Cancel the active request and close?","Close",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION) {
                    active.cancel(); dispose();
                }
            }
        });
        getRootPane().setDefaultButton(send);
    }

    private JPanel requestPanel() {
        JPanel panel = new JPanel(new MigLayout("insets 0,fill,wrap 1","[grow,fill]","[][grow,fill]"));
        panel.add(section("Request"));
        JTabbedPane tabs = new JTabbedPane();
        headers.setFont(new Font(Font.MONOSPACED,Font.PLAIN,13));
        JPanel hp = new JPanel(new MigLayout("fill,wrap 1","[grow,fill]","[][grow,fill]"));
        hp.add(new JLabel("One header per line, for example Content-Type: application/json"));
        hp.add(new JScrollPane(headers),"grow,push");
        tabs.addTab("Headers",hp);
        JPanel bp = new JPanel(new MigLayout("fill,wrap 1","[grow,fill]","[][grow,fill]"));
        JPanel controls = new JPanel(new MigLayout("insets 0","[][][][]"));
        controls.add(new JLabel("Body")); controls.add(bodyMode); controls.add(new JLabel("Highlight")); controls.add(bodyType);
        bp.add(controls);
        JPanel none = new JPanel(new MigLayout("fill")); none.add(new JLabel("No request body."),"center");
        bodyContent.add(none,"None"); bodyContent.add(new RTextScrollPane(requestBody),"Text");
        JPanel file = new JPanel(new MigLayout("fill,wrap 3","[][grow,fill][]"));
        fileRow(file,"Upload file",bodyFile);
        file.add(new JLabel("Sends raw file bytes. Set Content-Type in Headers if necessary."),"span");
        bodyContent.add(file,"File"); bp.add(bodyContent,"grow,push");
        tabs.addTab("Body",bp);
        JPanel ap = new JPanel(new MigLayout("wrap 2,fillx","[110!][grow,fill]"));
        ap.add(new JLabel("Type")); ap.add(auth);
        ap.add(new JLabel("Username")); ap.add(user);
        ap.add(new JLabel("Password / token")); ap.add(secret);
        ap.add(new JLabel("Stored only in memory for this session."),"span");
        tabs.addTab("Auth",ap);
        JPanel tp = new JPanel(new MigLayout("wrap 3,fillx","[130!][grow,fill][]"));
        tp.add(verify,"span");
        fileRow(tp,"Custom CA bundle",ca); fileRow(tp,"Client certificate",certificate); fileRow(tp,"Client private key",key);
        tabs.addTab("TLS",tp);
        JPanel op = new JPanel(new MigLayout("wrap 2,fillx","[][grow,fill]"));
        op.add(new JLabel("Timeout (seconds)")); op.add(timeout,"width 95!");
        op.add(redirects,"span");
        tabs.addTab("Options",op);
        panel.add(tabs,"grow,push");
        return panel;
    }

    private JPanel responsePanel() {
        JPanel p = new JPanel(new MigLayout("insets 0,fill,wrap 1","[grow,fill]","[][][grow,fill]"));
        JPanel line = new JPanel(new MigLayout("insets 0,fill","[][grow,fill][]"));
        line.add(section("Response")); line.add(status,"gapleft 12"); line.add(save);
        p.add(line,"growx"); p.add(detail);
        responseHeaders.setEditable(false); diagnostics.setEditable(false);
        responseHeaders.setFont(new Font(Font.MONOSPACED,Font.PLAIN,13));
        diagnostics.setFont(responseHeaders.getFont());
        responseTabs.addTab("Formatted",new RTextScrollPane(responseEditor));
        responseTabs.addTab("Raw body",new RTextScrollPane(rawEditor));
        responseTabs.addTab("Headers",new JScrollPane(responseHeaders));
        responseTabs.addTab("Diagnostics",new JScrollPane(diagnostics));
        p.add(responseTabs,"grow,push");
        return p;
    }

    private static JLabel section(String name) {
        JLabel l = new JLabel(name); l.setFont(l.getFont().deriveFont(Font.BOLD,15f)); return l;
    }
    private static RSyntaxTextArea editor(boolean editable) {
        var area = new RSyntaxTextArea(10,60);
        area.setEditable(editable); area.setCodeFoldingEnabled(true);
        area.setFont(new Font(Font.MONOSPACED,Font.PLAIN,13));
        area.setAntiAliasingEnabled(true);
        return area;
    }
    private static String syntax(String type) {
        return switch(type) {
            case "JSON" -> SyntaxConstants.SYNTAX_STYLE_JSON;
            case "XML" -> SyntaxConstants.SYNTAX_STYLE_XML;
            case "HTML" -> SyntaxConstants.SYNTAX_STYLE_HTML;
            default -> SyntaxConstants.SYNTAX_STYLE_NONE;
        };
    }
    private void fileRow(JPanel p,String label,JTextField field) {
        p.add(new JLabel(label)); p.add(field,"growx");
        JButton browse = new JButton("Browse…"); p.add(browse);
        browse.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            if (fc.showOpenDialog(this)==JFileChooser.APPROVE_OPTION) field.setText(fc.getSelectedFile().getAbsolutePath());
        });
    }
    private void changeAuth() {
        var type = (CurlRequest.AuthType) auth.getSelectedItem();
        user.setEnabled(type==CurlRequest.AuthType.BASIC || type==CurlRequest.AuthType.DIGEST);
        secret.setEnabled(type!=CurlRequest.AuthType.NONE);
    }
    private static Path path(JTextField f) {
        try { return f.getText().isBlank()?null:Path.of(f.getText().strip()); }
        catch (InvalidPathException ex) { throw new IllegalArgumentException("Invalid file path."); }
    }
    private CurlRequest snapshot() {
        var h = Arrays.stream(headers.getText().split("\\R")).filter(x->!x.isBlank()).toList();
        String mode = (String)bodyMode.getSelectedItem();
        char[] chars = secret.getPassword();
        try {
            var type = (CurlRequest.AuthType)auth.getSelectedItem();
            var authentication = type==CurlRequest.AuthType.NONE?CurlRequest.Auth.none():
                    new CurlRequest.Auth(type,user.isEnabled()?user.getText():"",new String(chars));
            if ("File".equals(mode) && path(bodyFile)==null) throw new IllegalArgumentException("Select a request file.");
            return new CurlRequest((String)method.getSelectedItem(),url.getText().strip(),h,
                    "Text".equals(mode)?requestBody.getText().getBytes(StandardCharsets.UTF_8):null,
                    "File".equals(mode)?path(bodyFile):null,authentication,
                    new CurlRequest.Tls(verify.isSelected(),path(ca),path(certificate),path(key)),
                    redirects.isSelected(),(Integer)timeout.getValue());
        } finally { Arrays.fill(chars,'\0'); }
    }

    private record Result(CurlResponse response,ResponseFormatter.View view) {}
    private void start() {
        if(active!=null) return;
        CurlRequest request;
        final String executable;
        try { timeout.commitEdit(); request=snapshot(); executable=CurlLocator.executable(); }
        catch(Exception ex) {
            JOptionPane.showMessageDialog(this,ex instanceof IllegalArgumentException?ex.getMessage():"Invalid request options.","Invalid request",JOptionPane.WARNING_MESSAGE); return;
        }
        boolean http = request.url().toLowerCase(Locale.ROOT).startsWith("http:");
        if ((!request.tls().verify() && !http) || (http && (request.auth().type()!=CurlRequest.AuthType.NONE || !request.headers().isEmpty() || request.body()!=null || request.bodyFile()!=null))) {
            String warning = http?"This HTTP request is not encrypted. Credentials, headers and body can be intercepted.":
                "TLS certificate verification is disabled. Your connection is vulnerable to interception.";
            if (JOptionPane.showConfirmDialog(this,warning+"\nContinue with this request?","Security warning",JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE)!=JOptionPane.YES_OPTION) return;
        }
        resetResponse();
        Cancellation token = new Cancellation(); active=token;
        send.setEnabled(false); clear.setEnabled(false); openSession.setEnabled(false); saveSession.setEnabled(false); cancel.setEnabled(true);
        progress.setVisible(true); progress.setIndeterminate(true);
        status.setText("Sending…"); detail.setText("Waiting for curl");
        new SwingWorker<Result,Void>() {
            @Override protected Result doInBackground() throws Exception {
                var response = new CurlExecutor(executable).execute(request,token);
                return new Result(response,ResponseFormatter.format(response));
            }
            @Override protected void done() {
                try {
                    var r = get();
                    if (token.isCancelled()) { status.setText("Cancelled"); detail.setText("Request cancelled."); }
                    else showResponse(r);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt(); status.setText("Interrupted");
                } catch (ExecutionException ex) {
                    status.setText("Execution failed");
                    detail.setText("Check curl installation, file access and request options.");
                    diagnostics.setText("Could not complete the request. No raw exception or credentials are logged.");
                    responseTabs.setSelectedIndex(3);
                } finally {
                    active=null; send.setEnabled(true); clear.setEnabled(true); openSession.setEnabled(true); saveSession.setEnabled(true); cancel.setEnabled(false);
                    progress.setIndeterminate(false); progress.setVisible(false);
                }
            }
        }.execute();
    }

    private void showResponse(Result result) {
        last=result.response();
        var v=result.view();
        status.setText(last.status()>0?"HTTP "+last.status()+(last.exitCode()!=0?" · transfer error":""):
                last.cancelled()?"Cancelled":"curl exit "+last.exitCode());
        status.setForeground(last.exitCode()!=0 || last.status()>=400?new Color(190,55,45):UIManager.getColor("Label.foreground"));
        detail.setText(String.format(Locale.ROOT,"%.3f s  ·  %,d bytes received  ·  %s",last.seconds(),last.downloaded(),last.note()));
        setEditor(responseEditor,v.formatted(),v.syntax()); setEditor(rawEditor,v.raw(),v.syntax());
        responseHeaders.setText(last.headers()); responseHeaders.setCaretPosition(0);
        diagnostics.setText("curl exit code: "+last.exitCode()+"\nHTTP status: "+last.status()+"\n"+last.note()+
                "\n\nRaw curl stderr is intentionally suppressed to avoid displaying request secrets.");
        diagnostics.setCaretPosition(0);
        save.setEnabled(last.body().length>0);
        if(last.exitCode()!=0 && last.status()==0) responseTabs.setSelectedIndex(3);
    }
    private static void setEditor(RSyntaxTextArea area,String text,String syntax) {
        area.setSyntaxEditingStyle(syntax); area.setText(text); area.setCaretPosition(0);
    }
    private void resetResponse() {
        last=null; save.setEnabled(false); status.setForeground(UIManager.getColor("Label.foreground"));
        responseEditor.setText(""); rawEditor.setText(""); responseHeaders.setText(""); diagnostics.setText("");
        responseTabs.setSelectedIndex(0);
    }
    private void clear() {
        if(active!=null) return;
        method.setSelectedItem("GET"); url.setText("http://localhost:8080/"); headers.setText("");
        bodyMode.setSelectedItem("None"); bodyType.setSelectedItem("Plain text"); requestBody.setText(""); bodyFile.setText("");
        auth.setSelectedItem(CurlRequest.AuthType.NONE); user.setText(""); secret.setText("");
        verify.setSelected(true); ca.setText(""); certificate.setText(""); key.setText("");
        redirects.setSelected(false); timeout.setValue(30); resetResponse();
        status.setText("Ready"); detail.setText("Native curl · HTTP / HTTPS");
    }
    private JMenuBar sessionMenu() {
        var bar = new JMenuBar();
        var menu = new JMenu("File");
        int ctrl = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        menu.add(menuItem("New session", KeyStroke.getKeyStroke(KeyEvent.VK_N,ctrl), this::newSession));
        menu.add(menuItem("Open session…", KeyStroke.getKeyStroke(KeyEvent.VK_O,ctrl), this::openSession));
        menu.add(menuItem("Save session", KeyStroke.getKeyStroke(KeyEvent.VK_S,ctrl), () -> saveSession(false)));
        menu.add(menuItem("Save session as…", KeyStroke.getKeyStroke(KeyEvent.VK_S,ctrl|InputEvent.SHIFT_DOWN_MASK), () -> saveSession(true)));
        bar.add(menu);
        var settings = new JMenu("Settings");
        settings.add(menuItem("Curl executable…",KeyStroke.getKeyStroke(KeyEvent.VK_COMMA,ctrl),this::openSettings));
        bar.add(settings);
        return bar;
    }

    private void openSettings() {
        if (active != null) {
            JOptionPane.showMessageDialog(this,"Wait for the current request or cancel it first.","Settings",JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        try {
            new SettingsDialog(this).setVisible(true);
        } catch (RuntimeException ex) {
            JOptionPane.showMessageDialog(this,"Could not open executable settings. Check local preference permissions.",
                    "Settings",JOptionPane.ERROR_MESSAGE);
        }
    }

    private static JMenuItem menuItem(String text, KeyStroke key, Runnable action) {
        var item = new JMenuItem(text);
        item.setAccelerator(key);
        item.addActionListener(e -> action.run());
        return item;
    }

    private void newSession() {
        if (active != null) return;
        if (JOptionPane.showConfirmDialog(this,"Clear the current request and start a new session?","New session",
                JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION) return;
        clear();
        sessionPath=null;
        sessionIncludesText=false;
        setTitle("CurlDesk 0.1.2");
    }

    private JFileChooser sessionChooser() {
        var fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter("CurlDesk session (*.curldesk.json)","json"));
        if (sessionPath != null) fc.setSelectedFile(sessionPath.toFile());
        return fc;
    }

    private void saveSession(boolean saveAs) {
        if (active != null) return;
        Path destination=sessionPath;
        if (saveAs || destination==null) {
            var fc=sessionChooser();
            if (destination==null) fc.setSelectedFile(new java.io.File("project"+SessionStore.EXTENSION));
            if (fc.showSaveDialog(this)!=JFileChooser.APPROVE_OPTION) return;
            destination=fc.getSelectedFile().toPath();
            if (!destination.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(SessionStore.EXTENSION))
                destination=destination.resolveSibling(destination.getFileName()+SessionStore.EXTENSION);
            if (Files.exists(destination) && JOptionPane.showConfirmDialog(this,"Replace this session file?","Save session",
                    JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION) return;
        }
        // No password field is ever read by session persistence.
        var includeBody = new JCheckBox("Include text request body",sessionIncludesText && "Text".equals(bodyMode.getSelectedItem()));
        includeBody.setEnabled("Text".equals(bodyMode.getSelectedItem()));
        JPanel warning = new JPanel(new MigLayout("insets 0,wrap 1"));
        warning.add(new JLabel("<html>Session JSON stores your URL (including query), ordinary headers,<br>" +
                "username, file paths and request settings in plain text.<br>" +
                "Passwords/tokens from Auth and credential-like headers are omitted.<br>" +
                "Review other fields for secrets before saving.</html>"));
        warning.add(includeBody);
        if (JOptionPane.showConfirmDialog(this,warning,"Save session",JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.WARNING_MESSAGE)!=JOptionPane.OK_OPTION) return;
        try {
            timeout.commitEdit();
            var session = new RequestSession(RequestSession.FORMAT_VERSION,(String)method.getSelectedItem(),
                    url.getText().strip(),headers.getText(),(String)bodyMode.getSelectedItem(),
                    (String)bodyType.getSelectedItem(),includeBody.isSelected()?requestBody.getText():"",
                    bodyFile.getText(),(CurlRequest.AuthType)auth.getSelectedItem(),user.getText(),
                    verify.isSelected(),ca.getText(),certificate.getText(),key.getText(),redirects.isSelected(),(Integer)timeout.getValue());
            SessionStore.save(destination,session);
            sessionPath=destination.toAbsolutePath().normalize();
            sessionIncludesText=includeBody.isSelected();
            setTitle("CurlDesk 0.1.2 — "+sessionPath.getFileName());
            status.setText("Session saved");
            detail.setText("Request settings saved; Auth secret and credential-like headers omitted.");
        } catch (IOException | RuntimeException | java.text.ParseException ex) {
            JOptionPane.showMessageDialog(this,"Could not save session. Check the URL, headers, field sizes and destination.",
                    "Save session failed",JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openSession() {
        if (active != null) return;
        var fc=sessionChooser();
        if (fc.showOpenDialog(this)!=JFileChooser.APPROVE_OPTION) return;
        Path source=fc.getSelectedFile().toPath();
        try {
            // Validate the entire file before changing the current request.
            RequestSession s=SessionStore.load(source);
            if (JOptionPane.showConfirmDialog(this,"Replace the current request with this session?\nReview URL, headers and local file paths before sending.",
                    "Open session",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION) return;
            clear();
            method.setSelectedItem(s.method()); url.setText(s.url()); headers.setText(s.headers());
            bodyMode.setSelectedItem(s.bodyMode()); bodyType.setSelectedItem(s.bodyType());
            requestBody.setText(s.textBody()); bodyFile.setText(s.bodyFile());
            auth.setSelectedItem(s.authType()); user.setText(s.username()); secret.setText("");
            verify.setSelected(s.verify()); ca.setText(s.ca()); certificate.setText(s.certificate()); key.setText(s.key());
            redirects.setSelected(s.redirects()); timeout.setValue(s.timeoutSeconds());
            sessionPath=source.toAbsolutePath().normalize();
            sessionIncludesText=!s.textBody().isEmpty();
            setTitle("CurlDesk 0.1.2 — "+sessionPath.getFileName());
            status.setText("Session loaded");
            detail.setText("Review request settings and re-enter any required credentials before sending.");
        } catch (IOException | RuntimeException ex) {
            JOptionPane.showMessageDialog(this,"Could not open session. Check the format, version and file permissions.",
                    "Open session failed",JOptionPane.ERROR_MESSAGE);
        }
    }

    private void saveBody() {
        if(last==null) return;
        var fc = new JFileChooser(); fc.setSelectedFile(new java.io.File("response.bin"));
        if(fc.showSaveDialog(this)!=JFileChooser.APPROVE_OPTION) return;
        Path destination=fc.getSelectedFile().toPath();
        if(Files.exists(destination) && JOptionPane.showConfirmDialog(this,"Replace existing file?","Save body",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION) return;
        try { Files.write(destination,last.body()); }
        catch(IOException ex) { JOptionPane.showMessageDialog(this,"Could not save response body.","Save failed",JOptionPane.ERROR_MESSAGE); }
    }
}
