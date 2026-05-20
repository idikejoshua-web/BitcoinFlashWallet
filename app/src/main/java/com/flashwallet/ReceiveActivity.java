package com.flashwallet;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.IBinder;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import com.journeyapps.barcodescanner.BarcodeEncoder;
public class ReceiveActivity extends AppCompatActivity {
    private ImageView qrImage; private TextView addressText; private Button copyBtn;
    private WalletService walletService; private boolean bound = false;
    private final ServiceConnection conn = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName cn, IBinder s) {
            walletService = ((WalletService.LocalBinder)s).getService(); bound = true;
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> generateQR(), 1500);
        }
        @Override public void onServiceDisconnected(ComponentName cn) { bound = false; }
    };
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState); setContentView(R.layout.activity_receive);
        qrImage = findViewById(R.id.qrCodeImage); addressText = findViewById(R.id.receiveAddressText);
        copyBtn = findViewById(R.id.copyReceiveAddressBtn);
        bindService(new Intent(this, WalletService.class), conn, BIND_AUTO_CREATE);
        copyBtn.setOnClickListener(v -> {
            String a = addressText.getText().toString();
            if (!a.isEmpty() && !a.equals("Loading...")) {
                ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("BTC", a));
                Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
            }
        });
    }
    private void generateQR() {
        if (!bound || walletService == null || !walletService.isReady()) { addressText.setText("Wallet not ready"); return; }
        String addr = walletService.getAddress();
        if (addr == null) { addressText.setText("Cannot get address"); return; }
        addressText.setText(addr);
        try {
            BitMatrix matrix = new MultiFormatWriter().encode("bitcoin:" + addr, BarcodeFormat.QR_CODE, 400, 400);
            qrImage.setImageBitmap(new BarcodeEncoder().createBitmap(matrix));
        } catch (Exception e) { Toast.makeText(this, "QR error", Toast.LENGTH_SHORT).show(); }
    }
    @Override protected void onDestroy() { super.onDestroy(); if (bound) unbindService(conn); }
}
