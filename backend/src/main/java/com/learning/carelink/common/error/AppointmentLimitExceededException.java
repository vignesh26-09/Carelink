package com.learning.carelink.common.error;


public class AppointmentLimitExceededException extends RuntimeException {
   public AppointmentLimitExceededException(String message){
    super(message);
   }    
}
