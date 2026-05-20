package com.flashwallet;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import androidx.appcompat.app.AppCompatActivity;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;
public class SendActivity extends AppCompatActivity {
    private EditText recipientAddress, amountInput, feeInput;
    private Button scanQRButton, sendButton; private CheckBox rbfCheckBox;
    private Spinner sendModeSpinner; private TextView resultText;
    private WalletService walletService; private boolean bound = false;
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName cn, IBinder service) {
            walletService = ((WalletService.LocalBinder)service).getService(); bound = true;
        }
        @Override public void onServiceDisconnected(ComponentName cn) { bound = false; }
    };
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState); setContentView(R.layout.activity_send);
        recipientAddress = findViewById(R.id.recipientAddress); amountInput = findViewById(R.id.amountInput);
        feeInput = findViewById(R.id.feeInput); scanQRButton = findViewById(R.id.scanQRButton);
        sendButton = findViewById(R.id.sendTransactionBtn); rbfCheckBox = findViewById(R.id.rbfCheckBox);
        sendModeSpinner = findViewById(R.id.sendModeSpinner); resultText = findViewById(R.id.resultText);
        bindService(new Intent(this, WalletService.class), connection, BIND_AUTO_CREATE);
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(this, R.array.send_modes, android.R.layout.simple_spinner_item);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sendModeSpinner.setAdapter(adapter);
        sendModeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos == 2) { recipientAddress.setHint("Enter TXID to bump"); amountInput.setVisibility(View.GONE); }
                else { recipientAddress.setHint("Recipient Address"); amountInput.setVisibility(View.VISIBLE); }
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        scanQRButton.setOnClickListener(v -> new IntentIntegrator(SendActivity.this).setDesiredBarcodeFormats(IntentIntegrator.QR_CODE).initiateScan());
        sendButton.setOnClickListener(v -> {
            int mode = sendModeSpinner.getSelectedItemPosition();
            if (mode == 2) bumpFee(); else sendSingle();
        });
    }
    private void sendSingle() {
        String to = recipientAddress.getText().toString().trim();
        String amt = amountInput.getText().toString().trim();
        String fee = feeInput.getText().toString().trim();
        if (to.isEmpty() || amt.isEmpty()) { Toast.makeText(this, "Fill all fields", Toast.LENGTH_SHORT).show(); return; }
        if (!bound || walletService == null) { Toast.makeText(this, "Wallet not ready", Toast.LENGTH_SHORT).show(); return; }
        sendButton.setEnabled(false); resultText.setVisibility(View.VISIBLE); resultText.setText("Sending...");
        new Thread(() -> {
            try {
                String result = rbfCheckBox.isChecked() ? walletService.getWalletUtils().sendWithRBF(to, amt, fee) : walletService.getWalletUtils().sendBitcoin(to, amt, fee);
                final String r = result;
                runOnUiThread(() -> { resultText.setText("Sent!\nTXID: " + r); resultText.setTextColor(0xFF4CAF50); sendButton.setEnabled(true); Toast.makeText(SendActivity.this, "Sent!", Toast.LENGTH_LONG).show(); });
            } catch (Exception e) {
                runOnUiThread(() -> { resultText.setText("Error: " + e.getMessage()); resultText.setTextColor(0xFFF44336); sendButton.setEnabled(true); });
            }
        }).start();
    }
    private void bumpFee() {
        String txid = recipientAddress.getText().toString().trim();
        String fee = feeInput.getText().toString().trim();
        if (txid.isEmpty() || fee.isEmpty()) { Toast.makeText(this, "Enter TXID and new fee", Toast.LENGTH_SHORT).show(); return; }
        if (!bound || walletService == null) { Toast.makeText(this, "Wallet not ready", Toast.LENGTH_SHORT).show(); return; }
        sendButton.setEnabled(false); resultText.setVisibility(View.VISIBLE); resultText.setText("Bumping...");
        new Thread(() -> {
            try {
                String newTxid = walletService.getWalletUtils().bumpFee(txid, fee);
                runOnUiThread(() -> { resultText.setText("Fee bumped!\nNew TXID: " + newTxid); resultText.setTextColor(0xFF4CAF50); sendButton.setEnabled(true); });
            } catch (Exception e) {
                runOnUiThread(() -> { resultText.setText("Error: " + e.getMessage()); resultText.setTextColor(0xFFF44336); sendButton.setEnabled(true); });
            }
        }).start();
    }
    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        IntentResult r = IntentIntegrator.parseActivityResult(req, res, data);
        if (r != null && r.getContents() != null) {
            String s = r.getContents().trim();
            if (s.startsWith("bitcoin:")) s = s.replace("bitcoin:", "").split("\\?")[0];
            recipientAddress.setText(s);
        }
    }
    @Override protected void onDestroy() { super.onDestroy(); if (bound) unbindService(connection); }
}
