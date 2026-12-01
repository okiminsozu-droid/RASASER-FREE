package com.rasaser.free.arinmax;
import org.junit.Test;
import static org.junit.Assert.*;
public class CompressionOptionsTest{
 @Test public void dimensions(){assertArrayEquals(new int[]{2048,1536},CompressionOptions.fit(4000,3000,2048));assertArrayEquals(new int[]{200,300},CompressionOptions.fit(200,300,2048));assertArrayEquals(new int[]{1,3072},CompressionOptions.fit(1,99999,3072));}
 @Test public void savings(){assertEquals(75,CompressionOptions.savingPercent(400,100));assertEquals(0,CompressionOptions.savingPercent(100,101));assertEquals(0,CompressionOptions.savingPercent(0,0));}
 @Test public void formats(){assertTrue(CompressionOptions.supported("image/jpeg"));assertTrue(CompressionOptions.supported("image/png"));assertFalse(CompressionOptions.supported("image/gif"));assertFalse(CompressionOptions.supported(null));}
}
