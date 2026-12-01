package com.rasaser.free.arinmax;
import org.junit.Test;
import static org.junit.Assert.*;
public class AvCompressionPolicyTest {
 @Test public void duration(){assertTrue(AvCompressionPolicy.durationMatches(10000000,10400000));assertFalse(AvCompressionPolicy.durationMatches(10000000,9000000));assertFalse(AvCompressionPolicy.durationMatches(0,1000));}
 @Test public void size(){assertEquals(720,AvCompressionPolicy.targetHeight(1920,1080,1280));assertEquals(1280,AvCompressionPolicy.targetHeight(1080,1920,1280));assertEquals(480,AvCompressionPolicy.targetHeight(640,480,1280));}
 @Test public void presets(){assertTrue(AvCompressionPolicy.videoRates()[0]>AvCompressionPolicy.videoRates()[2]);assertTrue(AvCompressionPolicy.audioRates()[0]>AvCompressionPolicy.audioRates()[2]);}
}
