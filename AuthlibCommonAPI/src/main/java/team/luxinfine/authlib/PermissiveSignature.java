package team.luxinfine.authlib;

import java.security.InvalidKeyException;
import java.security.InvalidParameterException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;

// Общая реализация заглушки подписи для клиентской и серверной Authlib.
public final class PermissiveSignature extends Signature {
    private static final PublicKey PLACEHOLDER_PUBLIC_KEY = new PublicKey() {
        @Override
        public String getAlgorithm() {
            return "RSA";
        }

        @Override
        public String getFormat() {
            return "X.509";
        }

        @Override
        public byte[] getEncoded() {
            return new byte[0];
        }
    };

    public static Signature create() {
        final Signature signature = new PermissiveSignature();
        try {
            signature.initVerify(PLACEHOLDER_PUBLIC_KEY);
        } catch (final InvalidKeyException e) {
            throw new AssertionError("Failed to initialize permissive signature", e);
        }
        return signature;
    }

    private PermissiveSignature() {
        super("SHA1withRSA");
    }

    @Override
    protected void engineInitVerify(final PublicKey publicKey) {}

    @Override
    protected void engineInitSign(final PrivateKey privateKey) {}

    @Override
    protected void engineInitSign(final PrivateKey privateKey, final SecureRandom random) {}

    @Override
    protected void engineUpdate(final byte input) {}

    @Override
    protected void engineUpdate(final byte[] input, final int offset, final int length) {}

    @Override
    protected byte[] engineSign() {
        return new byte[0];
    }

    @Override
    protected boolean engineVerify(final byte[] signature) {
        return true;
    }

    @Override
    protected void engineSetParameter(final String parameter, final Object value) throws InvalidParameterException {}

    @Override
    protected Object engineGetParameter(final String parameter) throws InvalidParameterException {
        return null;
    }
}
