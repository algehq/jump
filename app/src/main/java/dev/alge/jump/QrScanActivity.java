package dev.alge.jump;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Size;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.activity.ComponentActivity;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** QR scanner using Camera2 preview frames decoded with ZXing. */
public class QrScanActivity extends ComponentActivity {
    private TextureView texture;
    private TextView hint;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private ImageReader reader;
    private HandlerThread thread;
    private Handler handler;
    private String cameraId;
    private CaptureRequest.Builder previewBuilder;
    private volatile boolean decoded = false;
    private boolean torch = false;
    private boolean paused = false;
    private QRCodeReader qrReader;
    private Map<DecodeHintType, Object> qrHints;
    private byte[] frameBuf = new byte[0];
    private final ActivityResultLauncher<String> permLauncher = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
        if (granted) {
            hint.setText("Scan QR code");
            startCamera();
        } else {
            hint.setText("Camera permission is required to scan QR codes");
        }
    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        texture = new TextureView(this);
        root.addView(texture, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
                ensurePermissionAndStart();
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture surface) {
            }
        });

        // viewfinder frame
        View frame = new View(this) {
            @Override
            protected void onDraw(android.graphics.Canvas c) {
                super.onDraw(c);
                android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                p.setColor(0xFFFFFFFF);
                p.setStyle(android.graphics.Paint.Style.STROKE);
                p.setStrokeWidth(Ui.dp(QrScanActivity.this, 3));
                p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                int pad = Ui.dp(QrScanActivity.this, 3);
                int w = getWidth(), h = getHeight(), len = Math.min(w, h) / 6;
                float l = pad, t = pad, r = w - pad, b = h - pad;
                c.drawLine(l, t + len, l, t, p);
                c.drawLine(l, t, l + len, t, p);
                c.drawLine(r - len, t, r, t, p);
                c.drawLine(r, t, r, t + len, p);
                c.drawLine(l, b - len, l, b, p);
                c.drawLine(l, b, l + len, b, p);
                c.drawLine(r - len, b, r, b, p);
                c.drawLine(r, b - len, r, b, p);
            }
        };
        int size = (int) (Math.min(Ui.screenWidth(this), Ui.screenHeight(this)) * 0.72f);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(size, size, Gravity.CENTER);
        root.addView(frame, flp);

        hint = Ui.text(this, "Scan QR code", 14, 0xFFFFFFFF);
        hint.setGravity(Gravity.CENTER);
        hint.setShadowLayer(4, 0, 1, 0x99000000);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        hlp.topMargin = Ui.statusBarHeight(this) + Ui.dp(this, 72);
        root.addView(hint, hlp);

        ImageView close = new ImageView(this);
        close.setImageDrawable(Icons.get(this, Icons.CLOSE, 0xFFFFFFFF, 24));
        close.setScaleType(ImageView.ScaleType.CENTER);
        close.setBackground(Ui.rippleCircle(this, 0x33FFFFFF));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48), Gravity.TOP | Gravity.START);
        clp.topMargin = Ui.statusBarHeight(this) + Ui.dp(this, 8);
        clp.leftMargin = Ui.dp(this, 8);
        close.setOnClickListener(v -> finish());
        root.addView(close, clp);

        ImageView torchBtn = new ImageView(this);
        torchBtn.setImageDrawable(Icons.get(this, Icons.SUN, 0xFFFFFFFF, 24));
        torchBtn.setScaleType(ImageView.ScaleType.CENTER);
        torchBtn.setBackground(Ui.rippleCircle(this, 0x33FFFFFF));
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tlp.bottomMargin = Ui.dp(this, 48);
        torchBtn.setOnClickListener(v -> toggleTorch());
        root.addView(torchBtn, tlp);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) torchBtn.getLayoutParams();
            int mb = Ui.dp(QrScanActivity.this, 48) + Ui.navBlockInset(insets);
            if (lp.bottomMargin != mb) {
                lp.bottomMargin = mb;
                torchBtn.setLayoutParams(lp);
            }
            return insets;
        });

        setContentView(root);
        thread = new HandlerThread("jump-qr");
        thread.start();
        handler = new Handler(thread.getLooper());
        qrReader = new QRCodeReader();
        qrHints = new EnumMap<>(DecodeHintType.class);
        qrHints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
    }

    private void ensurePermissionAndStart() {
        if (paused) return;
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            hint.setText("Tap the screen to grant camera permission to scan the code");
            texture.setOnClickListener(v -> permLauncher.launch(Manifest.permission.CAMERA));
            permLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    @SuppressWarnings("MissingPermission")
    private void startCamera() {
        if (camera != null || paused) return;
        try {
            CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
            if (cm == null) {
                Ui.toast(this, "No camera");
                finish();
                return;
            }
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics ch = cm.getCameraCharacteristics(id);
                Integer facing = ch.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    cameraId = id;
                    break;
                }
            }
            if (cameraId == null) {
                Ui.toast(this, "No camera");
                finish();
                return;
            }
            CameraCharacteristics ch = cm.getCameraCharacteristics(cameraId);
            StreamConfigurationMap map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size best = null;
            if (map != null) {
                for (Size s : map.getOutputSizes(ImageFormat.YUV_420_888)) {
                    if (s.getWidth() <= 1280 && s.getHeight() <= 960) {
                        if (best == null || s.getWidth() * s.getHeight() > best.getWidth() * best.getHeight()) best = s;
                    }
                }
            }
            if (best == null) best = new Size(640, 480);
            reader = ImageReader.newInstance(best.getWidth(), best.getHeight(), ImageFormat.YUV_420_888, 2);
            reader.setOnImageAvailableListener(this::onFrame, handler);
            cm.openCamera(cameraId, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice c) {
                    if (paused) {
                        c.close();
                        return;
                    }
                    camera = c;
                    startPreview();
                }

                @Override
                public void onDisconnected(CameraDevice c) {
                    c.close();
                    camera = null;
                }

                @Override
                public void onError(CameraDevice c, int error) {
                    c.close();
                    camera = null;
                }
            }, handler);
        } catch (Throwable t) {
            Ui.toast(this, "No camera");
            finish();
        }
    }

    private void startPreview() {
        try {
            SurfaceTexture st = texture.getSurfaceTexture();
            if (st == null || camera == null) return;
            Surface surface = new Surface(st);
            final CaptureRequest.Builder b = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            previewBuilder = b;
            b.addTarget(surface);
            b.addTarget(reader.getSurface());
            b.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            b.set(CaptureRequest.FLASH_MODE, torch ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF);
            List<Surface> targets = new ArrayList<>();
            targets.add(surface);
            targets.add(reader.getSurface());
            camera.createCaptureSession(targets, new CameraCaptureSession.StateCallback() {
                @Override
                public void onConfigured(CameraCaptureSession s) {
                    session = s;
                    try {
                        session.setRepeatingRequest(b.build(), null, handler);
                    } catch (Throwable ignored) {
                    }
                }

                @Override
                public void onConfigureFailed(CameraCaptureSession s) {
                }
            }, handler);
        } catch (Throwable ignored) {
        }
    }

    private void toggleTorch() {
        if (camera == null || session == null || previewBuilder == null) return;
        try {
            torch = !torch;
            previewBuilder.set(CaptureRequest.FLASH_MODE, torch ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF);
            session.setRepeatingRequest(previewBuilder.build(), null, handler);
        } catch (Throwable ignored) {
        }
    }

    private void onFrame(ImageReader ir) {
        if (decoded || paused) return;
        Image img = null;
        try {
            img = ir.acquireLatestImage();
            if (img == null || decoded) return;
            Image.Plane[] planes = img.getPlanes();
            ByteBuffer buffer = planes[0].getBuffer();
            int w = img.getWidth(), h = img.getHeight();
            int remaining = buffer.remaining();
            if (frameBuf.length < remaining) frameBuf = new byte[remaining];
            buffer.get(frameBuf, 0, remaining);
            int rowStride = planes[0].getRowStride();
            PlanarYUVLuminanceSource source = new PlanarYUVLuminanceSource(frameBuf, rowStride, h, 0, 0, Math.min(w, rowStride), h, false);
            BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(source));
            Result result = null;
            try {
                result = qrReader.decode(bitmap, qrHints);
            } catch (Throwable ignored) {
            } finally {
                qrReader.reset();
            }
            if (result != null && result.getText() != null) {
                decoded = true;
                final String text = result.getText();
                runOnUiThread(() -> onDecoded(text));
            }
        } catch (Throwable ignored) {
        } finally {
            if (img != null) {
                try {
                    img.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void onDecoded(String text) {
        try {
            Intent i = new Intent(this, MainActivity.class);
            if (Urls.isAddress(text) || Urls.isHttp(text)) {
                i.setAction(Intent.ACTION_VIEW);
                i.setData(android.net.Uri.parse(Urls.hasScheme(text) ? text : Urls.normalizeAddress(text)));
            } else {
                i.setAction(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_TEXT, text);
            }
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
        } catch (Throwable ignored) {
        }
        finish();
    }

    private void stopCamera() {
        try {
            if (session != null) session.close();
        } catch (Throwable ignored) {
        }
        session = null;
        try {
            if (camera != null) camera.close();
        } catch (Throwable ignored) {
        }
        camera = null;
        try {
            if (reader != null) reader.close();
        } catch (Throwable ignored) {
        }
        reader = null;
        previewBuilder = null;
    }

    @Override
    protected void onPause() {
        paused = true;
        stopCamera();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        paused = false;
        if (texture != null && texture.isAvailable()) ensurePermissionAndStart();
    }

    @Override
    protected void onDestroy() {
        stopCamera();
        try {
            if (thread != null) thread.quitSafely();
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }
}
