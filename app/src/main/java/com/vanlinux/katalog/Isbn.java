package com.vanlinux.katalog;

import java.util.Locale;

/** Validate ISBN-10 and book EAN-13 (978/979), normalizing 10 to 13. */
public final class Isbn {
    private Isbn(){}
    public static String canonical(String input){
        if(input==null)return null;
        String s=input.replaceAll("[\\s-]","").toUpperCase(Locale.ROOT);
        if(s.matches("[0-9]{9}[0-9X]")){
            int sum=0;
            for(int i=0;i<10;i++)sum+=(s.charAt(i)=='X'?10:s.charAt(i)-'0')*(10-i);
            if(sum%11!=0)return null;
            String body="978"+s.substring(0,9);return body+checkDigit(body);
        }
        if(s.matches("97[89][0-9]{10}")&&checkDigit(s.substring(0,12))==s.charAt(12)-'0')return s;
        return null;
    }
    private static int checkDigit(String body){
        int sum=0;for(int i=0;i<12;i++)sum+=(body.charAt(i)-'0')*(i%2==0?1:3);
        return (10-sum%10)%10;
    }
}
