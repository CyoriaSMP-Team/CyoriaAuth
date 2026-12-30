/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.entity.Player
 */
package site.cyoria.authmefix.core;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import org.bukkit.entity.Player;

public final class TotpQrPresenter {
    private TotpQrPresenter() {
    }

    public static void send(Player player, String account, String secret) {
        try {
            BitMatrix m = new QRCodeWriter().encode("otpauth://totp/AuthMeFIX:" + account + "?secret=" + secret + "&issuer=AuthMeFIX", BarcodeFormat.QR_CODE, 25, 25);
            player.sendMessage("\u00a7eScan this TOTP QR, then confirm:");
            for (int y = 0; y < 25; y += 2) {
                StringBuilder row = new StringBuilder("\u00a7f");
                for (int x = 0; x < 25; ++x) {
                    row.append(m.get(x, y) ? "\u2588\u2588" : "  ");
                }
                player.sendMessage(row.toString());
            }
        }
        catch (Exception exception) {
            // empty catch block
        }
    }
}

