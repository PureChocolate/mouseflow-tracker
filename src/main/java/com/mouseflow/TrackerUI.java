package com.mouseflow;

import java.util.ArrayDeque;

import javafx.geometry.Point2D;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
import javafx.stage.Stage;

public class TrackerUI extends Application {

    private static final int MAX_PATH_POINTS = 80;
    private static final int CARD_PAD = 24;

    private final Label xLabel = new Label("0");
    private final Label yLabel = new Label("0");
    private final Label focusLabel = new Label("None");
    private final Label hoverLabel = new Label("None");

    private App engine;

    private Canvas pathCanvas;
    private GraphicsContext gc;
    private final ArrayDeque<Point2D> pathQueue = new ArrayDeque<>();
    private double minX, minY, totalW, totalH;

    @Override
    public void start(Stage stage) {
        focusLabel.setMaxWidth(Double.MAX_VALUE);
        focusLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
        hoverLabel.setMaxWidth(Double.MAX_VALUE);
        hoverLabel.setTextOverrun(OverrunStyle.ELLIPSIS);

        Label title = new Label("MouseFlow Tracker");
        title.getStyleClass().add("title-label");

        VBox xGroup = createStatGroup("X Position", xLabel);
        VBox yGroup = createStatGroup("Y Position", yLabel);
        VBox focusGroup = createStatGroup("Active Window", focusLabel);
        VBox hoverGroup = createStatGroup("Under Cursor", hoverLabel);

        HBox statsRow = new HBox(18);
        statsRow.getChildren().addAll(xGroup, yGroup, focusGroup, hoverGroup);
        HBox.setHgrow(xGroup, Priority.ALWAYS);
        HBox.setHgrow(yGroup, Priority.ALWAYS);
        HBox.setHgrow(focusGroup, Priority.ALWAYS);
        HBox.setHgrow(hoverGroup, Priority.ALWAYS);

        pathCanvas = new Canvas();
        pathCanvas.getStyleClass().add("path-canvas");

        Label pathTitle = new Label("Mouse Path");
        pathTitle.getStyleClass().add("path-title");

        VBox pathBox = new VBox(6, pathTitle, pathCanvas);
        VBox.setVgrow(pathBox, Priority.ALWAYS);

        VBox card = new VBox(18);
        card.getStyleClass().add("card");
        card.setPadding(new Insets(CARD_PAD));
        card.getChildren().addAll(title, statsRow, pathBox);
        VBox.setVgrow(card, Priority.ALWAYS);

        StackPane root = new StackPane(card);
        root.setPadding(new Insets(26));
        root.getStyleClass().add("root");

        Scene scene = new Scene(root, 700, 500);
        scene.getStylesheets().add(getClass().getResource("/styles.css").toExternalForm());
        stage.setTitle("MouseFlow Tracker");
        stage.setMinWidth(480);
        stage.setMinHeight(380);
        stage.setScene(scene);
        stage.show();

        pathCanvas.widthProperty().bind(pathBox.widthProperty().subtract(14));
        pathCanvas.heightProperty().bind(
            pathBox.heightProperty()
                .subtract(pathTitle.heightProperty())
                .subtract(pathBox.getSpacing())
                .subtract(4)
        );

        pathCanvas.widthProperty().addListener((obs, old, nw) -> pathQueue.clear());
        pathCanvas.heightProperty().addListener((obs, old, nh) -> pathQueue.clear());

        minX = Double.MAX_VALUE;
        minY = Double.MAX_VALUE;
        double maxX = Double.MIN_VALUE;
        double maxY = Double.MIN_VALUE;
        for (Screen s : Screen.getScreens()) {
            Rectangle2D bounds = s.getBounds();
            minX = Math.min(minX, bounds.getMinX());
            minY = Math.min(minY, bounds.getMinY());
            maxX = Math.max(maxX, bounds.getMaxX());
            maxY = Math.max(maxY, bounds.getMaxY());
        }
        totalW = maxX - minX;
        totalH = maxY - minY;
        if (totalW <= 0) totalW = 1920;
        if (totalH <= 0) totalH = 1080;

        gc = pathCanvas.getGraphicsContext2D();

        new Thread(() -> {
            App engine = new App(this);
            engine.startTracking();
            this.engine = engine;
        }).start();
    }

    private VBox createStatGroup(String title, Label valueLabel) {
        Label t = new Label(title);
        t.getStyleClass().add("stat-title");
        valueLabel.getStyleClass().add("stat-value");
        VBox box = new VBox(3, t, valueLabel);
        box.getStyleClass().add("stat-group");
        box.setMinWidth(90);
        return box;
    }

    public void updateLiveStats(int x, int y, String focus, String hover) {
        Platform.runLater(() -> {
            xLabel.setText(String.valueOf(x));
            yLabel.setText(String.valueOf(y));
            focusLabel.setText(focus.isEmpty() ? "Desktop" : focus);
            hoverLabel.setText(hover.isEmpty() ? "Desktop" : hover);
        });
    }

    public void updatePath(int rawX, int rawY) {
        double w = pathCanvas.getWidth();
        double h = pathCanvas.getHeight();
        if (w <= 0 || h <= 0) return;
        double nx = ((rawX - minX) / totalW) * w;
        double ny = ((rawY - minY) / totalH) * h;
        nx = clamp(nx, 2, w - 2);
        ny = clamp(ny, 2, h - 2);

        pathQueue.add(new Point2D(nx, ny));
        if (pathQueue.size() > MAX_PATH_POINTS) {
            pathQueue.removeFirst();
        }
        renderPath();
    }

    private void renderPath() {
        double w = pathCanvas.getWidth();
        double h = pathCanvas.getHeight();
        if (w <= 0 || h <= 0) return;
        gc.clearRect(0, 0, w, h);

        gc.setFill(Color.rgb(15, 23, 42, 0.95));
        gc.fillRect(0, 0, w, h);

        if (pathQueue.isEmpty()) return;

        gc.setStroke(Color.CYAN);
        gc.setLineWidth(1.8);
        Point2D prev = null;
        for (Point2D pt : pathQueue) {
            if (prev != null) {
                gc.strokeLine(prev.getX(), prev.getY(), pt.getX(), pt.getY());
            }
            prev = pt;
        }

        Point2D head = pathQueue.peekLast();
        if (head != null) {
            gc.setFill(Color.rgb(56, 189, 248, 0.9));
            gc.fillOval(head.getX() - 4, head.getY() - 4, 8, 8);
        }
    }

    private static double clamp(double val, double min, double max) {
        return Math.max(min, Math.min(max, val));
    }

    @Override
    public void stop() {
        System.out.println("Window closing... cleaning up threads.");
        if (engine != null) {
            engine.shutdown();
        }
        System.exit(0);
    }

    public static void main(String[] args) {
        launch(args);
    }
}