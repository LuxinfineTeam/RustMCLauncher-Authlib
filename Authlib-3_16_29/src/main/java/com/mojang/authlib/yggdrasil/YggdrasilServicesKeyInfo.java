package com.mojang.authlib.yggdrasil;

import com.mojang.authlib.properties.Property;
import team.luxinfine.authlib.PermissiveSignature;

import java.security.PublicKey;
import java.security.Signature;

public class YggdrasilServicesKeyInfo implements ServicesKeyInfo {
    private YggdrasilServicesKeyInfo(final PublicKey publicKey) {}

    public static ServicesKeyInfo createFromResources() {
        return new YggdrasilServicesKeyInfo(null);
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
