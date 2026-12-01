package com.rasaser.free.arinmax;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class CacheReportTest {
 private UnifiedScan.App app(String name,long cache,long external,String key){return new UnifiedScan.App(name,name,1000,cache,external,key);}
 @Test public void distinctUidTotals(){CacheReport.Totals t=CacheReport.totals(Arrays.asList(app("a",100,30,"1"),app("b",100,30,"1"),app("c",50,-1,"2")));assertEquals(150,t.total);assertEquals(30,t.external);assertEquals(2,t.known);assertEquals(1,t.externalKnown);}
 @Test public void compareSameMeasuredGroups(){assertEquals(70,CacheReport.reduction(Arrays.asList(app("a",100,30,"1"),app("b",100,30,"1")),Arrays.asList(app("a",30,0,"1"),app("c",999,0,"3"))));assertEquals(-1,CacheReport.reduction(Collections.emptyList(),Collections.emptyList()));}
}
