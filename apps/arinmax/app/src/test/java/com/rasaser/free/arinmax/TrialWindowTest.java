package com.rasaser.free.arinmax;
import org.junit.Test;
import static org.junit.Assert.*;
public class TrialWindowTest {
 @Test public void boundaries(){long s=1800000000000L;assertEquals(15,TrialWindow.daysLeft(s,s));assertEquals(14,TrialWindow.daysLeft(s,s+TrialWindow.DAY));assertEquals(1,TrialWindow.daysLeft(s,s+TrialWindow.DURATION-1));assertEquals(0,TrialWindow.daysLeft(s,s+TrialWindow.DURATION));assertEquals(0,TrialWindow.daysLeft(s,s-1));assertEquals(0,TrialWindow.daysLeft(0,s));}
}
