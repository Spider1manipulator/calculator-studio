package studio.calc.ui;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.HeaderDragType;
import javafx.scene.paint.Color;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.IndexRange;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import studio.calc.store.Notebook;
import studio.calc.ui.InstrumentGraphics.Icon;

import java.net.URL;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class Workbench implements KeyPanels.Actions, AutoCloseable {
    private final Notebook notebook;
    private final CalculatorEngine engine;
    private final ExecutorService storage = Executors.newSingleThreadExecutor(r ->
            new Thread(r, "calculator-notebook"));
    private final AudioFeedback audio = new AudioFeedback();
    private final ObservableList<Notebook.Entry> entries;
    private final StackPane root = new StackPane();
    private final VBox workspace = new VBox(14);
    private final HBox shortcuts = new HBox(13);
    private final GridPane decks = new GridPane();
    private final VBox display = new VBox(5);
    private final TextField input = new TextField();
    private final OrbitFlight orbit = new OrbitFlight();
    private final PixelScatter scatter = new PixelScatter();
    private final Label dataWord = new Label();
    private final Label result = new Label("0");
    private final Label displayState = new Label("实时预览");
    private final Label status = new Label("就绪");
    private final Region lamp = new Region();
    private final PauseTransition previewDelay = new PauseTransition(Duration.millis(65));
    private final PauseTransition toastDelay = new PauseTransition(Duration.seconds(1.8));
    private final FadeTransition resultFlash = new FadeTransition(Duration.millis(135), result);
    private final KeyPanels keyPanels;
    private final HistoryDrawer drawer;
    private final Button copy;
    private final Button soundButton;
    private final Button themeButton;
    private final ToggleButton deg = new ToggleButton("DEG");
    private final ToggleButton rad = new ToggleButton("RAD");
    private final Scene scene;
    private boolean dark;
    private boolean sound;
    private boolean degrees;
    private boolean scienceVisible = true;
    private int savedSelectionStart;
    private int savedSelectionEnd;
    private String validValue;
    private String currentStatus = "就绪";
    public Workbench(Notebook notebook, double width, double height) {
        this.notebook = notebook;
        dark = notebook.dark();
        sound = notebook.sound();
        degrees = notebook.degrees();
        entries = FXCollections.observableArrayList(notebook.entries());
        engine = new CalculatorEngine(degrees);
        root.setId("workbench");
        root.getStyleClass().add("workbench");
        workspace.getStyleClass().add("workspace");
        workspace.setMaxWidth(1140);
        workspace.setMinWidth(0);
        workspace.setMinHeight(Region.USE_PREF_SIZE);
        soundButton = KeyPanels.tool("toggleSound", "切换按键音", Icon.SOUND, this::toggleSound);
        themeButton = KeyPanels.tool("toggleTheme", "切换主题", Icon.SUN, this::toggleTheme);
        copy = KeyPanels.tool("copyResult", "复制结果 (Ctrl+Shift+C)", Icon.COPY, this::copyResult);
        keyPanels = new KeyPanels(this);
        drawer = new HistoryDrawer(entries, this::recall, this::clearHistory, () -> setHistory(false));
        decks.setHgap(12);
        decks.setMinHeight(245);
        decks.setPrefHeight(337);
        VBox.setVgrow(decks, Priority.ALWAYS);
        arrangePanels();
        workspace.getChildren().addAll(displayPanel(), decks, statusBar());
        StackPane backdrop = new StackPane(workspace);
        backdrop.getStyleClass().add("backdrop");
        backdrop.setMinWidth(0);
        ScrollPane shell = new ScrollPane(backdrop);
        shell.getStyleClass().add("shell");
        shell.setFitToWidth(true);
        shell.setFitToHeight(true);
        shell.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        shell.setFocusTraversable(false);
        StackPane content = new StackPane(shell, scatter, drawer);
        content.setId("workspaceContent");
        content.setMinHeight(0);
        VBox.setVgrow(content, Priority.ALWAYS);
        root.getChildren().add(new VBox(topBar(), content));
        root.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            if (event.getTarget() instanceof Button button && button.getStyleClass().contains("calc-key")) {
                scatter.emit(button, dark);
            }
        });
        scene = new Scene(root, width, height);
        URL css = Objects.requireNonNull(Workbench.class.getResource("/studio/calc/workbench.css"));
        scene.getStylesheets().add(css.toExternalForm());
        root.widthProperty().addListener((o,a,b) -> adapt(b.doubleValue(), root.getHeight()));
        root.heightProperty().addListener((o,a,b) -> adapt(root.getWidth(), b.doubleValue()));
        root.addEventFilter(KeyEvent.KEY_PRESSED, this::onKeyPressed);
        root.addEventFilter(KeyEvent.KEY_TYPED, this::onKeyTyped);
        root.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (input.isFocused() && event.getTarget() instanceof Button) {
                saveSelection(input.getSelection());
            }
        });
        root.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if (event.getTarget() instanceof Button button && button.getId() != null
                    && (button.getId().startsWith("key-") || button.getId().startsWith("fn-")
                    || button.getId().startsWith("symbol-") || button.getId().startsWith("group-"))) {
                Platform.runLater(() -> {
                    // 获得焦点会同步触发选区监听，先保留原编辑位置。
                    int start = savedSelectionStart;
                    int end = savedSelectionEnd;
                    input.requestFocus();
                    input.selectRange(start, end);
                });
            }
        });
        previewDelay.setOnFinished(e -> refreshPreview());
        toastDelay.setOnFinished(e -> status.setText(currentStatus));
        resultFlash.setFromValue(.55);
        resultFlash.setToValue(1);
        adapt(width, height);
        applyTheme();
        refreshSound();
        showAngle();
        refreshPreview();
        Platform.runLater(input::requestFocus);
    }

    public Scene scene() { return scene; }

    private HeaderBar topBar() {
        Label brand = new Label("弦算");
        brand.getStyleClass().add("brand");
        Label english = new Label("Calculator Studio");
        english.getStyleClass().add("brand-english");
        var narrowHeader = root.widthProperty().lessThan(620);
        english.visibleProperty().bind(narrowHeader.not());
        english.managedProperty().bind(english.visibleProperty());
        VBox name = new VBox(-1, brand, english);
        name.setAlignment(Pos.CENTER_LEFT);
        HBox identity = new HBox(12, InstrumentGraphics.mark(), name);
        identity.setAlignment(Pos.CENTER_LEFT);
        Button history = KeyPanels.tool("toggleHistory", "历史记录 (Ctrl+H)", Icon.HISTORY,
                () -> setHistory(true));
        history.textProperty().bind(javafx.beans.binding.Bindings.when(narrowHeader).then("").otherwise("历史记录"));
        history.getStyleClass().add("history-button");
        HBox tools = new HBox(7, history, themeButton, soundButton);
        tools.setAlignment(Pos.CENTER_RIGHT);
        HeaderBar bar = new HeaderBar(identity, null, tools);
        HeaderBar.setDragType(identity, HeaderDragType.DRAGGABLE_SUBTREE);
        bar.getStyleClass().add("topbar");
        return bar;
    }

    private VBox displayPanel() {
        display.setId("display");
        display.getStyleClass().add("display-card");
        Region active = new Region();
        active.getStyleClass().add("signal-lamp");
        HBox caption = new HBox(8, active, displayState);
        caption.setAlignment(Pos.CENTER_LEFT);
        displayState.getStyleClass().add("display-state");
        HBox unit = new HBox(1, deg, rad);
        unit.getStyleClass().add("unit-switch");
        deg.setId("angleDeg");
        rad.setId("angleRad");
        deg.getStyleClass().add("unit");
        rad.getStyleClass().add("unit");
        deg.setAccessibleText("使用角度制");
        rad.setAccessibleText("使用弧度制");
        deg.setOnAction(e -> changeAngle(true));
        rad.setOnAction(e -> changeAngle(false));
        HBox head = new HBox(8, caption, KeyPanels.spacer(), unit);
        head.setAlignment(Pos.CENTER_LEFT);

        input.setId("expression");
        input.getStyleClass().add("expression");
        input.setPromptText("输入表达式");
        input.setAccessibleText("表达式");
        input.setAlignment(Pos.CENTER_RIGHT);
        input.setMaxWidth(Double.MAX_VALUE);
        input.setTextFormatter(new TextFormatter<>(change -> {
            String token = normalizeInput(change.getText());
            if (change.isAdded() && (engine.committed() || token.equals(",") || token.equals(")"))) {
                CalculatorEngine.Edit edit = engine.insert(change.getControlText(), change.getRangeStart(),
                        change.getRangeEnd(), token);
                change.setRange(0, change.getControlText().length());
                change.setText(edit.text());
                change.setAnchor(edit.caret());
                change.setCaretPosition(edit.caret());
                if (engine.committed()) {
                    engine.edited();
                    previewDelay.playFromStart();
                }
            } else if (!token.equals(change.getText())) {
                change.setText(token);
            }
            return change;
        }));
        input.textProperty().addListener((o, old, text) -> {
            engine.edited();
            validValue = null;
            copy.setDisable(true);
            displayState.setText("实时预览");
            display.pseudoClassStateChanged(PseudoClass.getPseudoClass("error"), false);
            previewDelay.playFromStart();
        });
        input.selectionProperty().addListener((o, old, range) -> {
            if (input.isFocused()) saveSelection(range);
        });
        input.setOnMousePressed(e -> {
            if (engine.committed()) {
                engine.edited();
                refreshPreview();
            }
        });
        result.setId("result");
        result.getStyleClass().add("readout");
        result.setMinWidth(0);
        result.setMaxWidth(Double.MAX_VALUE);
        result.setAlignment(Pos.CENTER_RIGHT);
        result.setTextOverrun(javafx.scene.control.OverrunStyle.LEADING_ELLIPSIS);
        HBox.setHgrow(result, Priority.ALWAYS);
        HBox reading = new HBox(orbit, result);
        reading.setAlignment(Pos.BOTTOM_RIGHT);
        copy.setText("复制结果");
        copy.getStyleClass().add("display-copy");
        dataWord.getStyleClass().add("data-word");
        HBox tail = new HBox(dataWord, KeyPanels.spacer(), copy);
        tail.setAlignment(Pos.CENTER_RIGHT);
        display.getChildren().addAll(head, input, reading, tail);
        return display;
    }

    private HBox statusBar() {
        lamp.getStyleClass().add("status-lamp");
        status.setId("status");
        status.getStyleClass().add("status-text");
        status.setMinWidth(0);
        shortcuts.setAlignment(Pos.CENTER_RIGHT);
        shortcuts.getChildren().addAll(hint("Enter","计算"), hint("Esc","清空"), hint("Ctrl H","历史"));
        HBox footer = new HBox(8, lamp, status, KeyPanels.spacer(), shortcuts);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.getStyleClass().add("statusbar");
        return footer;
    }

    private HBox hint(String key, String caption) {
        Label shortcut = new Label(key);
        shortcut.getStyleClass().add("shortcut-key");
        Label meaning = new Label(caption);
        meaning.getStyleClass().add("shortcut-label");
        HBox pair = new HBox(5, shortcut, meaning);
        pair.setAlignment(Pos.CENTER_LEFT);
        return pair;
    }

    private void adapt(double width, double height) {
        orbit.resizeArt(width < 620);
        boolean compact = height < 620 || width < 700;
        root.pseudoClassStateChanged(PseudoClass.getPseudoClass("compact"), compact);
        root.pseudoClassStateChanged(PseudoClass.getPseudoClass("narrow"), width < 620);
        workspace.setSpacing(compact ? 8 : 14);
        decks.setPrefHeight(compact ? 254 : 337);
        shortcuts.setVisible(width >= 660);
        shortcuts.setManaged(width >= 660);
    }

    private void arrangePanels() {
        decks.getChildren().clear();
        decks.getColumnConstraints().clear();
        keyPanels.expand.setManaged(!scienceVisible);
        keyPanels.expand.setVisible(!scienceVisible);
        if (scienceVisible) {
            ColumnConstraints scienceCol = new ColumnConstraints();
            scienceCol.setPercentWidth(38);
            ColumnConstraints numCol = new ColumnConstraints();
            numCol.setPercentWidth(62);
            decks.getColumnConstraints().addAll(scienceCol, numCol);
            decks.add(keyPanels.scientific, 0, 0);
            decks.add(keyPanels.standard, 1, 0);
        } else {
            ColumnConstraints numCol = new ColumnConstraints();
            numCol.setPercentWidth(100);
            decks.getColumnConstraints().add(numCol);
            decks.add(keyPanels.standard, 0, 0);
        }
        keyPanels.scientific.setMinWidth(0);
        keyPanels.standard.setMinWidth(0);
        GridPane.setVgrow(keyPanels.scientific, Priority.ALWAYS);
        GridPane.setVgrow(keyPanels.standard, Priority.ALWAYS);
    }

    @Override public void toggleScience() {
        scienceVisible = !scienceVisible;
        arrangePanels();
        input.requestFocus();
    }

    private IndexRange selection() {
        return input.isFocused() ? input.getSelection() : new IndexRange(savedSelectionStart, savedSelectionEnd);
    }

    private void saveSelection(IndexRange range) {
        savedSelectionStart = range.getStart();
        savedSelectionEnd = range.getEnd();
    }

    static String normalizeInput(String value) {
        StringBuilder normalized = null;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            char replacement = ch >= '\uFF01' && ch <= '\uFF5E' ? (char) (ch - 0xFEE0)
                    : ch == '\u3000' ? ' ' : ch;
            if (replacement != ch && normalized == null) {
                normalized = new StringBuilder(value.length()).append(value, 0, i);
            }
            if (normalized != null) normalized.append(replacement);
        }
        return normalized == null ? value : normalized.toString();
    }

    @Override public void insert(String value) {
        var s = selection();
        apply(engine.insert(input.getText(), s.getStart(), s.getEnd(), value));
    }

    @Override public void template(String value) {
        var s = selection();
        apply(engine.template(input.getText(), s.getStart(), s.getEnd(), value));
    }

    @Override public void clear() { apply(new CalculatorEngine.Edit("", 0)); }

    @Override public void sign() {
        var s = selection();
        apply(engine.toggleSign(input.getText(), s.getStart(), s.getEnd()));
    }

    @Override public void backspace() {
        var s = selection();
        apply(engine.backspace(input.getText(), s.getStart(), s.getEnd()));
    }

    private void apply(CalculatorEngine.Edit edit) {
        engine.edited();
        savedSelectionStart = edit.caret();
        savedSelectionEnd = edit.caret();
        input.setText(edit.text());
        Platform.runLater(() -> {
            input.requestFocus();
            input.selectRange(edit.caret(), edit.caret());
        });
        previewDelay.stop();
        refreshPreview();
        tick();
    }

    private void refreshPreview() {
        String expression = input.getText();
        if (expression.isBlank()) {
            validValue = null;
            updateDisplay("0", "实时预览", "就绪", false);
            return;
        }
        try {
            validValue = engine.preview(expression);
            updateDisplay(validValue, "实时预览", "可计算", false);
        } catch (IllegalArgumentException ex) {
            validValue = null;
            updateDisplay("…", "正在编辑", ex.getMessage(), false);
        }
    }

    @Override public void calculate() {
        previewDelay.stop();
        if (input.getText().isBlank() || engine.committed()) return;
        try {
            String expression = input.getText();
            validValue = engine.commit(expression);
            String saved = validValue;
            boolean angle = degrees;
            entries.add(0, new Notebook.Entry(expression, saved, angle));
            if (entries.size() > 50) entries.remove(50, entries.size());
            persist(() -> notebook.add(expression, saved, angle));
            updateDisplay(saved, "计算结果", "已计入历史", false);
            orbit.launch();
            resultFlash.playFromStart();
            input.positionCaret(input.getLength());
        } catch (IllegalArgumentException ex) {
            validValue = null;
            updateDisplay("—", "计算错误", ex.getMessage(), true);
        }
        if (sound) audio.play(validValue == null ? AudioFeedback.Tone.ERROR : AudioFeedback.Tone.RESULT);
        input.requestFocus();
    }

    private void updateDisplay(String text, String heading, String message, boolean failed) {
        result.setText(text);
        dataWord.setText("");
        if (validValue != null && validValue.matches("-?[0-9]{1,12}")) {
            long number = Long.parseLong(validValue);
            dataWord.setText("HEX  " + (number < 0 ? "−" : "") + "0x" + Long.toHexString(Math.abs(number)).toUpperCase(java.util.Locale.ROOT));
        }
        result.setTooltip(text.length() > 15 ? new Tooltip(text) : null);
        result.pseudoClassStateChanged(PseudoClass.getPseudoClass("long-value"), text.length() > 16);
        result.pseudoClassStateChanged(PseudoClass.getPseudoClass("very-long-value"), text.length() > 29);
        displayState.setText(heading);
        currentStatus = message;
        status.setText(message);
        status.setTooltip(new Tooltip(message));
        toastDelay.stop();
        display.pseudoClassStateChanged(PseudoClass.getPseudoClass("error"), failed);
        status.pseudoClassStateChanged(PseudoClass.getPseudoClass("error"), failed);
        lamp.pseudoClassStateChanged(PseudoClass.getPseudoClass("error"), failed);
        copy.setDisable(validValue == null);
    }

    private void onKeyPressed(KeyEvent event) {
        KeyCode key = event.getCode();
        if (key == KeyCode.H && event.isShortcutDown()) {
            setHistory(!drawer.isVisible());
        } else if (key == KeyCode.ESCAPE) {
            if (drawer.isVisible()) setHistory(false); else clear();
        } else if (drawer.isVisible()) {
            return;
        } else if (key == KeyCode.C && event.isShortcutDown()
                && (event.isShiftDown() || selection().getLength() == 0)) {
            copyResult();
        } else if (key == KeyCode.ENTER && !event.isShortcutDown() && input.isFocused()) {
            calculate();
        } else if (key == KeyCode.F9) {
            sign();
        } else if (key == KeyCode.BACK_SPACE && !event.isShortcutDown()) {
            backspace();
        } else if (key == KeyCode.EQUALS && !event.isShiftDown() && !event.isShortcutDown()) {
            calculate();
        } else if (input.isFocused() && (key.isNavigationKey() || (key == KeyCode.A && event.isShortcutDown()))) {
            if (engine.committed()) {
                engine.edited();
                refreshPreview();
            }
            return;
        } else {
            return;
        }
        event.consume();
    }

    private void onKeyTyped(KeyEvent event) {
        if (drawer.isVisible() || event.isShortcutDown() || event.isAltDown()) return;
        String chars = event.getCharacter();
        if (chars.equals("=")) {
            calculate();
            event.consume();
        } else if (!chars.isBlank() && chars.chars().noneMatch(Character::isISOControl)) {
            if (!input.isFocused()) {
                insert(chars);
                event.consume();
            } else {
                tick();
            }
        }
    }

    private void setHistory(boolean show) {
        drawer.showDrawer(show);
        if (!show) input.requestFocus();
    }

    private void recall(Notebook.Entry entry) {
        engine.edited();
        setAngle(entry.degrees());
        input.setText(entry.expression());
        input.positionCaret(input.getLength());
        previewDelay.stop();
        refreshPreview();
        setHistory(false);
        toast("已回填表达式");
    }

    private void clearHistory() {
        entries.clear();
        persist(notebook::clear);
    }

    private void changeAngle(boolean value) {
        setAngle(value);
        previewDelay.stop();
        refreshPreview();
        input.requestFocus();
        tick();
    }

    private void setAngle(boolean value) {
        if (degrees != value) {
            degrees = value;
            engine.setDegrees(value);
            persist(() -> notebook.setDegrees(value));
        }
        showAngle();
    }

    private void showAngle() {
        deg.setSelected(degrees);
        rad.setSelected(!degrees);
    }

    private void toggleTheme() {
        boolean next = !dark;
        dark = next;
        applyTheme();
        persist(() -> notebook.setDark(next));
        input.requestFocus();
    }

    private void applyTheme() {
        scene.setFill(Color.web(dark ? "#171427" : "#ece8f6"));
        orbit.theme(dark);
        root.pseudoClassStateChanged(PseudoClass.getPseudoClass("light"), !dark);
        replaceTool(themeButton, dark ? Icon.SUN : Icon.MOON, dark ? "切换到浅色主题" : "切换到深色主题");
    }

    private void toggleSound() {
        boolean next = !sound;
        sound = next;
        refreshSound();
        persist(() -> notebook.setSound(next));
        input.requestFocus();
        tick();
    }

    private void refreshSound() {
        replaceTool(soundButton, sound ? Icon.SOUND : Icon.MUTE, sound ? "关闭按键音" : "开启按键音");
    }

    private void replaceTool(Button button, Icon icon, String tip) {
        button.setGraphic(InstrumentGraphics.icon(icon, 16));
        button.setTooltip(new Tooltip(tip));
        button.setAccessibleText(tip);
    }

    private void copyResult() {
        if (validValue == null) return;
        ClipboardContent content = new ClipboardContent();
        content.putString(validValue);
        if (Clipboard.getSystemClipboard().setContent(content)) toast("结果已复制");
        input.requestFocus();
    }

    private void toast(String text) {
        status.setText(text);
        toastDelay.playFromStart();
    }

    private void tick() { if (sound) audio.play(AudioFeedback.Tone.KEY); }

    private void persist(Runnable operation) {
        storage.execute(() -> {
            try { operation.run(); }
            catch (RuntimeException ex) { Platform.runLater(() -> toast("无法保存到本地")); }
        });
    }

    @Override public void close() {
        orbit.stopFlight();
        scatter.stop();
        audio.close();
        storage.shutdown();
        try { storage.awaitTermination(2, TimeUnit.SECONDS); }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
    }
}
