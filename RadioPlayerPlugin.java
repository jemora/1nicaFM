package com.radio1nicafm.app;

import android.content.ComponentName;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import androidx.core.content.ContextCompat;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.concurrent.ExecutionException;

@CapacitorPlugin(name = "RadioPlayer")
public class RadioPlayerPlugin extends Plugin {
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ListenableFuture<MediaController> controllerFuture;
    private MediaController controller;
    private Runnable startupTimeout;

    @Override
    public void load() {
        SessionToken token = new SessionToken(getContext(),
            new ComponentName(getContext(), RadioPlaybackService.class));
        controllerFuture = new MediaController.Builder(getContext(), token).buildAsync();
        controllerFuture.addListener(() -> {
            try {
                controller = controllerFuture.get();
                controller.addListener(new Player.Listener() {
                    @Override
                    public void onIsPlayingChanged(boolean isPlaying) {
                        if (isPlaying) clearStartupTimeout();
                        sendState();
                    }

                    @Override
                    public void onPlayWhenReadyChanged(boolean playWhenReady, int reason) {
                        if (!playWhenReady) clearStartupTimeout();
                        sendState();
                    }

                    @Override
                    public void onPlayerError(PlaybackException error) {
                        clearStartupTimeout();
                        JSObject data = new JSObject();
                        data.put("message", error.getMessage());
                        notifyListeners("playbackError", data);
                        sendState();
                    }
                });
                sendState();
            } catch (ExecutionException e) {
                notifyError("No se pudo conectar al reproductor: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                notifyError("Se interrumpió la conexión al reproductor.");
            }
        }, ContextCompat.getMainExecutor(getContext()));
    }

    private void withController(PluginCall call, Runnable action) {
        controllerFuture.addListener(() -> {
            if (controller == null) {
                call.reject("No se pudo conectar al reproductor de radio.");
                return;
            }
            action.run();
        }, ContextCompat.getMainExecutor(getContext()));
    }

    @PluginMethod
    public void play(PluginCall call) {
        String url = call.getString("url");
        if (url == null || !url.startsWith("https://")) {
            call.reject("La URL del stream debe usar HTTPS.");
            return;
        }
        withController(call, () -> {
            MediaItem item = new MediaItem.Builder()
                .setUri(Uri.parse(url))
                .setMediaMetadata(new MediaMetadata.Builder()
                    .setTitle("Radio 1nicaFM")
                    .setArtist("En vivo")
                    .build())
                .build();
            controller.setMediaItem(item);
            controller.prepare();
            controller.play();
            clearStartupTimeout();
            startupTimeout = () -> {
                if (!controller.isPlaying() && controller.getPlayWhenReady()) {
                    controller.pause();
                    notifyError("Tiempo de espera agotado al conectar al stream.");
                }
            };
            mainHandler.postDelayed(startupTimeout, 30000);
            call.resolve();
        });
    }

    @PluginMethod
    public void pause(PluginCall call) {
        withController(call, () -> {
            clearStartupTimeout();
            controller.pause();
            call.resolve();
        });
    }

    @PluginMethod
    public void setVolume(PluginCall call) {
        Double volume = call.getDouble("volume");
        if (volume == null || volume < 0 || volume > 1) {
            call.reject("El volumen debe estar entre 0 y 1.");
            return;
        }
        withController(call, () -> {
            controller.setVolume(volume.floatValue());
            call.resolve();
        });
    }

    @PluginMethod
    public void getState(PluginCall call) {
        withController(call, () -> {
            call.resolve(state());
        });
    }

    private JSObject state() {
        JSObject data = new JSObject();
        data.put("playing", controller.isPlaying());
        data.put("playWhenReady", controller.getPlayWhenReady());
        return data;
    }

    private void sendState() {
        if (controller != null) notifyListeners("playbackState", state());
    }

    private void notifyError(String message) {
        JSObject data = new JSObject();
        data.put("message", message);
        notifyListeners("playbackError", data);
    }

    private void clearStartupTimeout() {
        if (startupTimeout != null) {
            mainHandler.removeCallbacks(startupTimeout);
            startupTimeout = null;
        }
    }

    @Override
    protected void handleOnDestroy() {
        clearStartupTimeout();
        MediaController.releaseFuture(controllerFuture);
    }
}
