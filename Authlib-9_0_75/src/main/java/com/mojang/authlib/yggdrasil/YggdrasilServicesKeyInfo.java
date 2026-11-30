package com.mojang.authlib.yggdrasil;

import com.mojang.authlib.minecraft.client.MinecraftClient;
import com.mojang.authlib.properties.Property;
import team.luxinfine.authlib.PermissiveSignature;

import java.net.URL;
import java.security.PublicKey;
import java.security.Signature;
import java.util.List;

public class YggdrasilServicesKeyInfo implements ServicesKeyInfo {
    private static final ServicesKeyInfo PERMISSIVE_KEY = new YggdrasilServicesKeyInfo(null);
    private YggdrasilServicesKeyInfo(final PublicKey publicKey) {}

    public static ServicesKeyInfo parse(final byte[] keyBytes) {
        return PERMISSIVE_KEY;
    }

    public static ServicesKeySet get(final URL url, final MinecraftClient client) {
        final List<ServicesKeyInfo> keys = List.of(PERMISSIVE_KEY);
        return type -> keys;
    }

    @Override
    public Signature signature() {
        return PermissiveSignature.create();
    }

    @Override
    public int keyBitCount() {
        return 4096;
    }

    @Override
    public boolean validateProperty(final Property property) {
        return true;
    }
}
