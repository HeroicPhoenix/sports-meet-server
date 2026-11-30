package com.sports.rulesv5;
public class RuleException extends RuntimeException {
    public final String code;
    public RuleException(String code,String message){super(message);this.code=code;}
    public static void require(boolean condition,String code,String message){if(!condition)throw new RuleException(code,message);}
}
