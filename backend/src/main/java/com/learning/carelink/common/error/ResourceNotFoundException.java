package com.learning.carelink.common.error;
import java.lang.RuntimeException;
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message){
        super(message);
    }
}
