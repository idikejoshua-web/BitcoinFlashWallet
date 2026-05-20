package com.flashwallet;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.Context;
import android.os.IBinder;
import androidx.appcompat.app.AppCompatActivity;
public class MainActivity extends AppCompatActivity {
    private WalletService walletService; private boolean bound = false; private Handler handler;
    private TextView balanceText, balanceFiat, walletAddressText, statusText;
    private Button sendButton, receiveButton, copyAddressBtn, multiSigButton;
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName cn, IBinder service) {
            walletService = ((WalletService.LocalBinder)service).getService(); bound = true; startUpdatingUI();
        }
        @Override public void onServiceDisconnected(ComponentName cn) { bound = false; }
    };
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState); setContentView(R.layout.activity_main);
        handler = new Handler();
        balanceText = findViewById(R.id.balanceText); balanceFiat = findViewById(R.id.balanceFiat);
        walletAddressText = findViewById(R.id.walletAddressText); statusText = findViewById(R.id.statusText);
        sendButton = findViewById(R.id.sendButton); receiveButton = findViewById(R.id.receiveButton);
        copyAddressBtn = findViewById(R.id.copyAddressBtn); multiSigButton = findViewById(R.id.multiSigButton);
        sendButton.setOnClickListener(v -> startActivity(new Intent(this, SendActivity.class)));
        receiveButton.setOnClickListener(v -> startActivity(new Intent(this, ReceiveActivity.class)));
        multiSigButton.setOnClickListener(v -> startActivity(new Intent(this, MultiSigActivity.class)));
        copyAddressBtn.setOnClickListener(v -> {
            String addr = walletAddressText.getText().toString();
            if (!addr.equals("Loading...")) {
                ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("BTC", addr));
                Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
            }
        });
        bindService(new Intent(this, WalletService.class), connection, BIND_AUTO_CREATE);
        startService(new Intent(this, WalletService.class));
    }
    private void startUpdatingUI() {
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (bound && walletService != null && walletService.isReady()) {
                    balanceText.setText(walletService.getBalance());
                    String addr = walletService.getAddress();
                    if (addr != null) walletAddressText.setText(addr);
                    statusText.setText("Connected - Testnet");
                } else if (bound && walletService != null) {
                    statusText.setText("Syncing..."); handler.postDelayed(this, 2000);
                }
            }
        }, 1000);
    }
    @Override protected void onDestroy() { super.onDestroy(); if (bound) unbindService(connection); }
}
