package com.cpr3663.autocreation;

import com.cpr3663.autocreation.controllers.AboutController;
import com.cpr3663.autocreation.nodes.Field;
import com.cpr3663.autocreation.nodes.TopBar;
import com.cpr3663.autocreation.objects.Event;
import com.cpr3663.autocreation.util.*;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;
import javafx.concurrent.Task;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.CheckBox;
import javafx.scene.control.SplitPane;
import javafx.scene.image.Image;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.io.IOException;
import java.util.Objects;

public class Main extends Application {
    private static final BooleanProperty fieldFlipped = new SimpleBooleanProperty(false);

    @Override
    public void start(Stage stage) throws IOException {
        AppStateManager.getInstance().setHostServices(getHostServices());

        Node topBar = TopBar.getTopBar(stage);
        FXMLLoader eventsFxml = new FXMLLoader(Main.class.getResource("events-view.fxml"));
        FXMLLoader editorFxml = new FXMLLoader(Main.class.getResource("editor-view.fxml"));

        // Creating and defining the VBox and SplitPane
        SplitPane splitPane = new SplitPane();
        splitPane.getItems().addAll(eventsFxml.load(), new Pane(), editorFxml.load());
        setField(splitPane);
        Platform.runLater(() -> splitPane.setDividerPositions(0.1, 0.85));
        VBox.setVgrow(splitPane, Priority.ALWAYS);
        VBox vBox = new VBox(topBar, splitPane);

        Rectangle overlay = new Rectangle();
        overlay.widthProperty().bind(vBox.widthProperty());
        overlay.heightProperty().bind(vBox.heightProperty());
        overlay.setFill(Color.BLACK);
        overlay.setMouseTransparent(true);
        overlay.setOpacity(0);

        StackPane root = new StackPane(vBox, overlay);
        AppStateManager.getInstance().setRoot(root);

        // Creating scene and setting stage properties
        Scene scene = new Scene(root, Constants.App.DEFAULT_WIDTH, Constants.App.DEFAULT_HEIGHT);
        stage.initStyle(StageStyle.UNDECORATED);
        stage.setScene(scene);
        MiscHelper.addResizeListener(stage);
        stage.show();
        stage.toFront();
        stage.requestFocus();
        Image icon = new Image(Objects.requireNonNull(PopUpHelper.class.getResource(Constants.Paths.APP_ICON)).toExternalForm());
        stage.getIcons().add(icon);
        MiscHelper.initThemes();
        MiscHelper.setTheme(stage);

        stage.setOnCloseRequest(e -> {
            e.consume();
            MiscHelper.closeRequest();
        });

        // Add Listeners
        AppStateManager.getInstance().themeProperty().addListener(run(() -> MiscHelper.setTheme(stage)));
        fieldFlipped.addListener(run(setField(splitPane)));
        AppStateManager.getInstance().fieldImageProperty().addListener(run(setField(splitPane)));
        AppStateManager.getInstance().robotSizeProperty().addListener(run(setField(splitPane)));
        AppStateManager.getInstance().openAutoNameProperty().addListener(run(() -> {
            AppStateManager.getInstance().setMetaEditing();
            FileHelper.open();
            AppStateManager.getInstance().saveState();
        }));
        AppStateManager.getInstance().eventsProperty().addListener((ListChangeListener<Event>) change -> {
            while (change.next()) {
                if (change.wasAdded() || change.wasRemoved() || change.wasPermutated())
                    AppStateManager.getInstance().setIsSaved(false);
                if (change.wasAdded()) {
                    for (Event event : change.getAddedSubList())
                        event.setOnChangeCallback(() -> {
                            AppStateManager.getInstance().setIsSaved(false);
                            AppStateManager.getInstance().eventsProperty().forceRefresh();
                        });
                }
                if (change.wasRemoved()) for (Event event : change.getRemoved()) event.setOnChangeCallback(null);
            }
        });
        AppStateManager.getInstance().eventsProperty().addListener((ListChangeListener<Event>) change -> {
            if (AppStateManager.getInstance().isNotFieldEditing()) {
                setField(splitPane).run();
            }

        });
        AppStateManager.getInstance().selectedIndexProperty().addListener(run(() -> {
            if (AppStateManager.getInstance().isNotFieldEditing()) Field.Helper.updateSelection();
            if (AppStateManager.getInstance().isNotEditorEditing()) {
                FXMLLoader editorFxml2 = new FXMLLoader(Main.class.getResource("editor-view.fxml"));
                try {
                    splitPane.getItems().set(2, editorFxml2.load());
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }
        }));

        FileHelper.open();
        AppStateManager.getInstance().setIsSaved(true);
        checkForUpdate();
    }

    private static Runnable setField(SplitPane splitPane) {
        return () -> {
            double[] dividerPos = splitPane.getDividerPositions();

            Pane fieldPane = Field.getFieldPane(fieldFlipped.get());
            CheckBox flipField = new CheckBox("Field Flipped");
            flipField.selectedProperty().bindBidirectional(fieldFlipped);
            VBox.setVgrow(fieldPane, Priority.ALWAYS);
            VBox vbox = new VBox(flipField, fieldPane);
            vbox.setPadding(new Insets(5));

            splitPane.getItems().set(1, vbox);
            splitPane.setDividerPositions(dividerPos);
        };
    }

    private static <T> ChangeListener<T> run(Runnable runnable) {
        return (observable, oldValue, newValue) -> runnable.run();
    }

    public void checkForUpdate() {
        GitHubUpdateChecker updateChecker = new GitHubUpdateChecker();
        Task<AboutController.UpdateResult> task = new Task<>() {
            @Override
            protected AboutController.UpdateResult call() throws Exception {
                return updateChecker.checkForUpdates();
            }
        };

        task.setOnSucceeded(e -> {
            AboutController.UpdateResult result = task.getValue();
            if (result.isUpdateAvailable()) {
                String url = updateChecker.getLatestReleaseUrl();
                Toast.Builder.of(result.getMessage() + System.lineSeparator()).link("Click Here For Update", url).duration(10_000).bkgdColor(Color.color(0.0, 0.25, 0.0)).show();
            }
        });

        task.setOnFailed(e -> {});

        Thread thread = new Thread(task, "startup-update-check");
        thread.setDaemon(true);
        thread.start();
    }
}
