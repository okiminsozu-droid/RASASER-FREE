package com.rasaser.free.arinmax;
import org.junit.Test;
import static org.junit.Assert.*;
public class MaintenancePolicyTest{
 @Test public void intervals(){assertEquals(86400000L,MaintenancePolicy.interval(1));assertEquals(604800000L,MaintenancePolicy.interval(7));assertEquals(2592000000L,MaintenancePolicy.interval(30));assertFalse(MaintenancePolicy.validDays(2));}
 @Test public void usage(){assertEquals(90,MaintenancePolicy.percent(1000,100));assertEquals(0,MaintenancePolicy.percent(100,100));assertEquals(100,MaintenancePolicy.percent(100,0));assertEquals(-1,MaintenancePolicy.percent(0,0));assertEquals(-1,MaintenancePolicy.percent(10,11));}
 @Test public void thresholds(){assertTrue(MaintenancePolicy.validThreshold(90));assertFalse(MaintenancePolicy.validThreshold(91));assertEquals(30,MaintenancePolicy.HISTORY_LIMIT);}
}
