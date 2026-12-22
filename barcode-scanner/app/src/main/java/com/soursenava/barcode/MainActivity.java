package com.soursenava.barcode;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.core.TorchState;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends ComponentActivity {
    private static final int REQUEST_CAMERA = 100;
    private static final String PREFS_NAME = "barcode_history";
    private static final String KEY_HISTORY = "history";

    private PreviewView previewView;
    private TextView resultText;
    private TextView historyText;
    private Button torchButton;
    private Button copyButton;
    private Button clearButton;
    private BarcodeScanner scanner;
    private Camera camera;
    private SharedPreferences preferences;
    private final List<String> history = new ArrayList<>();
    private String currentValue = "";
    private String currentFormat = "";
    private long lastScanTime;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        previewView = findViewById(R.id.previewView);
        resultText = findViewById(R.id.resultText);
        historyText = findViewById(R.id.historyText);
        torchButton = findViewById(R.id.torchButton);
        copyButton = findViewById(R.id.copyButton);
        clearButton = findViewById(R.id.clearButton);
        preferences = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        scanner = BarcodeScanning.getClient(new BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
                .build());
        loadHistory();
        copyButton.setOnClickListener(v -> copyCurrent());
        clearButton.setOnClickListener(v -> clearAll());
        torchButton.setOnClickListener(v -> toggleTorch());
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQUEST_CAMERA);
        }
    }

    private void startCamera() {
        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());
        ImageAnalysis analysis = new ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build();
        analysis.setAnalyzer(ContextCompat.getMainExecutor(this), this::analyzeImage);
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                ProcessCameraProvider provider = future.get();
                provider.unbindAll();
                camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA,
                        preview, analysis);
            } catch (Exception e) {
                resultText.setText("Camera error: " + e.getMessage());
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void analyzeImage(ImageProxy image) {
        if (image.getImage() == null) {
            image.close();
            return;
        }
        InputImage inputImage = InputImage.fromMediaImage(image.getImage(),
                image.getImageInfo().getRotationDegrees());
        scanner.process(inputImage)
                .addOnSuccessListener(barcodes -> {
                    if (!barcodes.isEmpty()) {
                        Barcode barcode = barcodes.get(0);
                        String value = barcode.getRawValue();
                        if (value != null && !value.isEmpty()) {
                            onBarcode(value, barcode.getFormat());
                        }
                    }
                })
                .addOnCompleteListener(task -> image.close());
    }

    private void onBarcode(String value, int format) {
        long now = System.currentTimeMillis();
        if (value.equals(currentValue) && now - lastScanTime < 2000) {
            return;
        }
        lastScanTime = now;
        currentValue = value;
        currentFormat = formatName(format);
        resultText.setText(value + "\n" + currentFormat);
        history.add(0, value + " [" + currentFormat + "]");
        if (history.size() > 20) {
            history.remove(history.size() - 1);
        }
        saveHistory();
        updateHistory();
        vibrate();
    }

    private String formatName(int format) {
        switch (format) {
            case Barcode.FORMAT_EAN_13:
                return "EAN-13";
            case Barcode.FORMAT_EAN_8:
                return "EAN-8";
            case Barcode.FORMAT_UPC_A:
                return "UPC-A";
            case Barcode.FORMAT_UPC_E:
                return "UPC-E";
            case Barcode.FORMAT_CODE_128:
                return "CODE-128";
            case Barcode.FORMAT_CODE_39:
                return "CODE-39";
            case Barcode.FORMAT_QR_CODE:
                return "QR CODE";
            case Barcode.FORMAT_DATA_MATRIX:
                return "DATA MATRIX";
            case Barcode.FORMAT_PDF417:
                return "PDF417";
            case Barcode.FORMAT_AZTEC:
                return "AZTEC";
            default:
                return "BARCODE";
        }
    }

    private void vibrate() {
        Vibrator vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(50,
                    VibrationEffect.DEFAULT_AMPLITUDE));
        } else {
            vibrator.vibrate(50);
        }
    }

    private void copyCurrent() {
        if (currentValue.isEmpty()) {
            Toast.makeText(this, "No barcode to copy", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("Barcode", currentValue));
        Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
    }

    private void clearAll() {
        currentValue = "";
        currentFormat = "";
        resultText.setText("Point the camera at a barcode");
        history.clear();
        saveHistory();
        updateHistory();
    }

    private void toggleTorch() {
        if (camera == null) {
            Toast.makeText(this, "Camera not ready", Toast.LENGTH_SHORT).show();
            return;
        }
        Integer state = camera.getCameraInfo().getTorchState().getValue();
        boolean enabled = state != null && state == TorchState.ON;
        camera.getCameraControl().enableTorch(!enabled);
    }

    private void loadHistory() {
        history.clear();
        String saved = preferences.getString(KEY_HISTORY, "");
        if (saved != null && !saved.isEmpty()) {
            for (String item : saved.split("\\n")) {
                history.add(item);
            }
        }
        updateHistory();
    }

    private void saveHistory() {
        preferences.edit().putString(KEY_HISTORY, TextUtils.join("\n", history)).apply();
    }

    private void updateHistory() {
        historyText.setText(history.isEmpty() ? "No history" : TextUtils.join("\n", history));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CAMERA) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startCamera();
            } else {
                resultText.setText("Camera permission required");
            }
        }
    }

    @Override
    protected void onDestroy() {
        if (scanner != null) {
            scanner.close();
        }
        super.onDestroy();
    }
}
