package com.flashwallet;
import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.util.Log;
import com.flashwallet.utils.WalletUtils;
import java.io.File;
public class WalletService extends Service {
    private static final String TAG = "WalletService";
    private final IBinder binder = new LocalBinder();
    private WalletUtils walletUtils;
    private boolean isRunning = false;
    public class LocalBinder extends Binder { WalletService getService() { return WalletService.this; } }
    @Override public void onCreate() { super.onCreate(); }
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!isRunning) initializeWallet();
        return START_STICKY;
    }
    @Override public IBinder onBind(Intent intent) { return binder; }
    private void initializeWallet() {
        new Thread(() -> {
            try {
                walletUtils = new WalletUtils(true);
                File walletDir = new File(getFilesDir(), "bitcoin-wallet");
                walletDir.mkdirs();
                walletUtils.initializeWallet(walletDir, "flash-wallet");
                isRunning = true;
                Log.d(TAG, "Wallet initialized");
            } catch (Exception e) { Log.e(TAG, "Wallet init failed", e); }
        }).start();
    }
    public WalletUtils getWalletUtils() { return walletUtils; }
    public boolean isReady() { return walletUtils != null && walletUtils.getWallet() != null; }
    public String getBalance() { return walletUtils != null ? walletUtils.getBalance() : "0 BTC"; }
    public String getAddress() { return walletUtils != null ? walletUtils.getWalletAddress() : null; }
    public String sendTransaction(String toAddress, String amount, String fee) {
        try { return walletUtils.sendBitcoin(toAddress, amount, fee); }
        catch (Exception e) { Log.e(TAG, "Send failed", e); return "Error: " + e.getMessage(); }
    }
    @Override public void onDestroy() { super.onDestroy(); if (walletUtils != null) walletUtils.shutdown(); isRunning = false; }
}
