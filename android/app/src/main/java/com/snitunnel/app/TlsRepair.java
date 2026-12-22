package com.snitunnel.app;

import java.util.Locale;
import javax.net.ssl.SSLException;

/** Chooses a bounded, session-only repair when the TLS probe fails. */
final class TlsRepair {
    enum Step { VERIFY_NAME, FRAGMENT, TLS12 }

    private TlsRepair() { }

    static boolean isTlsFailure(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof SSLException) return true;
            String message = t.getMessage();
            if (message == null) continue;
            String lower = message.toLowerCase(Locale.US);
            if (lower.contains("tls") || lower.contains("ssl") || lower.contains("handshake")) return true;
        }
        return false;
    }

    static boolean isCertificateFailure(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            String message = t.getMessage();
            if (message == null) continue;
            String lower = message.toLowerCase(Locale.US);
            if (lower.contains("certificate") || lower.contains("x509")
                    || lower.contains("not valid for") || lower.contains("certpath")) return true;
        }
        return false;
    }

    /** The next repair to try, or null when nothing (else) applies. */
    static Step next(Throwable failure, boolean verifyDone, boolean fragmentDone, boolean tls12Done) {
        if (!isTlsFailure(failure)) return null;
        if (!verifyDone && isCertificateFailure(failure)) return Step.VERIFY_NAME;
        if (!fragmentDone) return Step.FRAGMENT;
        if (!tls12Done) return Step.TLS12;
        return null;
    }
}
