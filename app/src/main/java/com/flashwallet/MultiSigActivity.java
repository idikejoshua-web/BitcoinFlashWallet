package com.flashwallet;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import androidx.appcompat.app.AppCompatActivity;
import com.flashwallet.utils.WalletUtils;
import org.bitcoinj.core.Address;
import org.bitcoinj.core.ECKey;
import org.bitcoinj.script.Script;
import org.bitcoinj.script.ScriptBuilder;
import java.util.ArrayList;
import java.util.List;
public class MultiSigActivity extends AppCompatActivity {
    private EditText pubKeyInput, thresholdInput;
    private Button addKeyBtn, generateBtn;
    private LinearLayout pubKeysContainer;
    private TextView resultText;
    private List<String> pubKeys = new ArrayList<>();
    private WalletService walletService; private boolean bound = false;
    private final ServiceConnection conn = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName cn, IBinder s) {
            walletService = ((WalletService.LocalBinder)s).getService(); bound = true;
        }
        @Override public void onServiceDisconnected(ComponentName cn) { bound = false; }
    };
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState); setContentView(R.layout.activity_multisig);
        pubKeyInput = findViewById(R.id.pubKeyInput); thresholdInput = findViewById(R.id.thresholdInput);
        addKeyBtn = findViewById(R.id.addPubKeyBtn); generateBtn = findViewById(R.id.generateAddressBtn);
        pubKeysContainer = findViewById(R.id.pubKeysContainer); resultText = findViewById(R.id.resultText);
        bindService(new Intent(this, WalletService.class), conn, BIND_AUTO_CREATE);
        addKeyBtn.setOnClickListener(v -> {
            String key = pubKeyInput.getText().toString().trim();
            if (key.isEmpty()) { Toast.makeText(this, "Enter a public key", Toast.LENGTH_SHORT).show(); return; }
            pubKeys.add(key); pubKeyInput.setText("");
            TextView kv = new TextView(this);
            kv.setText(pubKeys.size() + ". " + key.substring(0, Math.min(20, key.length())) + "...");
            kv.setPadding(8, 4, 8, 4); pubKeysContainer.addView(kv);
        });
        generateBtn.setOnClickListener(v -> {
            String t = thresholdInput.getText().toString().trim();
            if (t.isEmpty()) { Toast.makeText(this, "Enter threshold", Toast.LENGTH_SHORT).show(); return; }
            int threshold = Integer.parseInt(t);
            if (threshold > pubKeys.size()) { Toast.makeText(this, "Threshold > keys", Toast.LENGTH_SHORT).show(); return; }
            if (!bound || walletService == null || !walletService.isReady()) { Toast.makeText(this, "Wallet not ready", Toast.LENGTH_SHORT).show(); return; }
            try {
                WalletUtils utils = walletService.getWalletUtils();
                List<ECKey> keys = new ArrayList<>();
                for (String pk : pubKeys) keys.add(ECKey.fromPublicOnly(hexToBytes(pk)));
                Script msig = ScriptBuilder.createMultiSigOutputScript(threshold, keys);
                Address addr = Address.fromP2SHScript(utils.getParams(), msig);
                resultText.setText("MultiSig Address: " + addr + "\n" + threshold + "-of-" + pubKeys.size() + "\nRedeem Script:\n" + bytesToHex(msig.getProgram()));
            } catch (Exception e) { resultText.setText("Error: " + e.getMessage()); }
        });
    }
    private byte[] hexToBytes(String s) { byte[] data = new byte[s.length()/2]; for (int i=0;i<s.length();i+=2) data[i/2]=(byte)((Character.digit(s.charAt(i),16)<<4)+Character.digit(s.charAt(i+1),16)); return data; }
    private String bytesToHex(byte[] b) { StringBuilder sb = new StringBuilder(); for (byte x : b) sb.append(String.format("%02x",x)); return sb.toString(); }
    @Override protected void onDestroy() { super.onDestroy(); if (bound) unbindService(conn); }
}
