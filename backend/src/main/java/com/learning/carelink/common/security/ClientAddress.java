package com.learning.carelink.common.security;

import java.net.InetAddress;
import java.net.UnknownHostException;

public final class ClientAddress {
    private ClientAddress() {}
    public static String literal(String address) {
        if(address==null) return null;
        String value=address.split("%",2)[0];
        if(!value.matches("[0-9.]+") && !(value.contains(":") && value.matches("[0-9a-fA-F:.]+"))) return null;
        try { return InetAddress.getByName(value).getHostAddress(); }
        catch(UnknownHostException ex) { return null; }
    }
}
