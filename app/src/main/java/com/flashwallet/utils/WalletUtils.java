package com.flashwallet.utils;
import org.bitcoinj.core.Address;
import org.bitcoinj.core.Coin;
import org.bitcoinj.core.ECKey;
import org.bitcoinj.core.InsufficientMoneyException;
import org.bitcoinj.core.NetworkParameters;
import org.bitcoinj.core.Sha256Hash;
import org.bitcoinj.core.Transaction;
import org.bitcoinj.core.TransactionInput;
import org.bitcoinj.crypto.TransactionSignature;
import org.bitcoinj.params.MainNetParams;
import org.bitcoinj.params.TestNet3Params;
import org.bitcoinj.script.Script;
import org.bitcoinj.script.ScriptBuilder;
import org.bitcoinj.wallet.SendRequest;
import org.bitcoinj.wallet.Wallet;
import org.bitcoinj.wallet.WalletFiles;
import org.bitcoinj.kits.WalletAppKit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
public class WalletUtils {
    private static final Logger log = LoggerFactory.getLogger(WalletUtils.class);
    private Wallet wallet;
    private WalletAppKit kit;
    private NetworkParameters params;
    public static final long RBF_SEQUENCE = 0xFFFFFFFDL;
    public WalletUtils(boolean isTestnet) {
        this.params = isTestnet ? TestNet3Params.get() : MainNetParams.get();
    }
    public void initializeWallet(File directory, String fileName) {
        kit = new WalletAppKit(params, directory, fileName) {
            @Override protected void onSetupCompleted() { wallet = kit.wallet(); }
        };
        kit.setBlockingStartup(true);
        kit.setDownloadListener(progress -> log.info("Sync: {}%", progress));
        try {
            kit.startAsync();
            kit.awaitSync();
            wallet.autosaveToFile(new File(directory, fileName + ".wallet"), 3, TimeUnit.SECONDS);
            log.info("Wallet ready. Address: {}", getCurrentAddress());
        } catch (Exception e) { log.error("Init failed", e); }
    }
    public Address getCurrentAddress() { return wallet != null ? wallet.currentReceiveAddress() : null; }
    public String getBalance() { return wallet != null ? wallet.getBalance().toFriendlyString() : "0 BTC"; }
    public Coin getBalanceCoin() { return wallet != null ? wallet.getBalance() : Coin.ZERO; }

    // Standard send
    public String sendBitcoin(String toAddress, String amountBtc, String feeSatPerVb) throws Exception {
        if (wallet == null) throw new IllegalStateException("Wallet not initialized");
        SendRequest req = SendRequest.to(Address.fromString(params, toAddress), Coin.parseCoin(amountBtc));
        req.allowUnconfirmed = true;
        if (feeSatPerVb != null && !feeSatPerVb.isEmpty()) req.feePerKb = Coin.valueOf(Long.parseLong(feeSatPerVb) * 1000);
        wallet.completeTx(req); wallet.commitTx(req.tx); kit.peerGroup().broadcastTransaction(req.tx);
        return req.tx.getTxId().toString();
    }

    // RBF send
    public String sendWithRBF(String toAddress, String amountBtc, String feeSatPerVb) throws Exception {
        if (wallet == null) throw new IllegalStateException("Wallet not initialized");
        Transaction tx = new Transaction(params);
        tx.addOutput(Coin.parseCoin(amountBtc), Address.fromString(params, toAddress));
        SendRequest req = SendRequest.forTx(tx);
        req.allowUnconfirmed = true;
        if (feeSatPerVb != null && !feeSatPerVb.isEmpty()) req.feePerKb = Coin.valueOf(Long.parseLong(feeSatPerVb) * 1000);
        wallet.completeTx(req);
        for (TransactionInput input : tx.getInputs()) input.setSequenceNumber(RBF_SEQUENCE);
        wallet.signTransaction(req); wallet.commitTx(tx); kit.peerGroup().broadcastTransaction(tx);
        return tx.getTxId().toString();
    }

    // Bump fee
    public String bumpFee(String originalTxId, String newFeeSatPerVb) throws Exception {
        if (wallet == null) throw new IllegalStateException("Wallet not initialized");
        Transaction origTx = wallet.getTransaction(Sha256Hash.wrap(originalTxId));
        if (origTx == null) throw new IllegalArgumentException("Tx not found");
        if (origTx.getConfidence().getDepthInBlocks() > 0) throw new IllegalStateException("Already confirmed");
        for (TransactionInput in : origTx.getInputs())
            if (in.getSequenceNumber() > RBF_SEQUENCE) throw new IllegalStateException("Not RBF enabled");
        long feePerVb = (newFeeSatPerVb != null && !newFeeSatPerVb.isEmpty()) ? Long.parseLong(newFeeSatPerVb) : 50;
        Map<Address, Coin> recipients = new HashMap<>();
        Address changeAddr = wallet.currentChangeAddress();
        for (org.bitcoinj.core.TransactionOutput out : origTx.getOutputs()) {
            Address addr = out.getScriptPubKey().getToAddress(params);
            if (addr != null && !addr.equals(changeAddr)) recipients.merge(addr, out.getValue(), Coin::add);
        }
        Transaction bumpTx = new Transaction(params);
        for (Map.Entry<Address, Coin> e : recipients.entrySet()) bumpTx.addOutput(e.getValue(), e.getKey());
        SendRequest req = SendRequest.forTx(bumpTx);
        req.allowUnconfirmed = true; req.feePerKb = Coin.valueOf(feePerVb * 1000);
        wallet.completeTx(req);
        for (TransactionInput input : bumpTx.getInputs()) input.setSequenceNumber(RBF_SEQUENCE);
        wallet.signTransaction(req); wallet.commitTx(bumpTx); kit.peerGroup().broadcastTransaction(bumpTx);
        return bumpTx.getTxId().toString();
    }

    // Batch send
    public String sendBatch(Map<String, String> recipients, String feeSatPerVb) throws Exception {
        if (wallet == null) throw new IllegalStateException("Wallet not initialized");
        Transaction tx = new Transaction(params); Coin total = Coin.ZERO;
        for (Map.Entry<String, String> e : recipients.entrySet()) {
            Coin amt = Coin.parseCoin(e.getValue());
            tx.addOutput(amt, Address.fromString(params, e.getKey()));
            total = total.add(amt);
        }
        if (wallet.getBalance().isLessThan(total)) throw new InsufficientMoneyException(total.subtract(wallet.getBalance()));
        SendRequest req = SendRequest.forTx(tx); req.allowUnconfirmed = true;
        if (feeSatPerVb != null && !feeSatPerVb.isEmpty()) req.feePerKb = Coin.valueOf(Long.parseLong(feeSatPerVb) * 1000);
        wallet.completeTx(req); wallet.commitTx(tx); kit.peerGroup().broadcastTransaction(tx);
        return tx.getTxId().toString();
    }
    public String sendBatchWithRBF(Map<String, String> recipients, String feeSatPerVb) throws Exception {
        if (wallet == null) throw new IllegalStateException("Wallet not initialized");
        Transaction tx = new Transaction(params);
        for (Map.Entry<String, String> e : recipients.entrySet())
            tx.addOutput(Coin.parseCoin(e.getValue()), Address.fromString(params, e.getKey()));
        SendRequest req = SendRequest.forTx(tx); req.allowUnconfirmed = true;
        if (feeSatPerVb != null && !feeSatPerVb.isEmpty()) req.feePerKb = Coin.valueOf(Long.parseLong(feeSatPerVb) * 1000);
        wallet.completeTx(req);
        for (TransactionInput input : tx.getInputs()) input.setSequenceNumber(RBF_SEQUENCE);
        wallet.signTransaction(req); wallet.commitTx(tx); kit.peerGroup().broadcastTransaction(tx);
        return tx.getTxId().toString();
    }

    // Multisig
    public Address createMultiSigAddress(List<ECKey> publicKeys, int threshold) throws Exception {
        if (publicKeys.size() < threshold) throw new IllegalArgumentException("Need >= " + threshold + " keys");
        Script msig = ScriptBuilder.createMultiSigOutputScript(threshold, publicKeys);
        Address addr = Address.fromP2SHScript(params, msig);
        log.info("{}-of-{} multisig: {}", threshold, publicKeys.size(), addr);
        return addr;
    }

    public String getWalletAddress() { Address a = getCurrentAddress(); return a != null ? a.toString() : null; }
    public NetworkParameters getParams() { return params; }
    public Wallet getWallet() { return wallet; }
    public WalletAppKit getKit() { return kit; }
    public void shutdown() { if (kit != null) { try { kit.stopAsync(); kit.awaitTerminated(); } catch (Exception e) { log.error("Shutdown err", e); } } }
}
