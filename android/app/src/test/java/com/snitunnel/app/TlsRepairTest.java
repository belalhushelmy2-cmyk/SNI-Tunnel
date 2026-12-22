package com.snitunnel.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.net.ConnectException;
import javax.net.ssl.SSLHandshakeException;

public class TlsRepairTest {
    private static SSLHandshakeException certificate() {
        return new SSLHandshakeException("x509: certificate is valid for server.example, not ea.com");
    }

    @Test public void certificateFailureTriesTheVerificationNameFirst() {
        assertEquals(TlsRepair.Step.VERIFY_NAME, TlsRepair.next(certificate(), false, false, false));
    }

    @Test public void genericTlsFailureSkipsTheNameRepair() {
        assertEquals(TlsRepair.Step.FRAGMENT, TlsRepair.next(new SSLHandshakeException("connection closed"), false, false, false));
    }

    @Test public void repairsAreBoundedAndOrdered() {
        SSLHandshakeException failure = new SSLHandshakeException("handshake timeout");
        assertEquals(TlsRepair.Step.FRAGMENT, TlsRepair.next(failure, true, false, false));
        assertEquals(TlsRepair.Step.TLS12, TlsRepair.next(failure, true, true, false));
        assertNull(TlsRepair.next(failure, true, true, true));
    }

    @Test public void nonTlsFailuresAreNotRepaired() {
        assertFalse(TlsRepair.isTlsFailure(new ConnectException("Connection refused")));
        assertNull(TlsRepair.next(new ConnectException("Connection refused"), false, false, false));
    }

    @Test public void wrappedCertificateErrorsAreRecognized() {
        Exception wrapped = new Exception("Both HTTPS providers failed: SSLHandshakeException: x509: certificate signed by unknown authority",
                new SSLHandshakeException("x509: certificate signed by unknown authority"));
        assertTrue(TlsRepair.isCertificateFailure(wrapped));
        assertEquals(TlsRepair.Step.VERIFY_NAME, TlsRepair.next(wrapped, false, false, false));
    }
}
