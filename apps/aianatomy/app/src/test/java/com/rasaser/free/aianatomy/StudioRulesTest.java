package com.rasaser.free.aianatomy;
import org.junit.Test;
import static org.junit.Assert.*;
public class StudioRulesTest {
    @Test public void normalEndpoint(){assertEquals("https://example.org/api",StudioRules.endpoint(" https://example.org/api/ "));}
    @Test(expected=IllegalArgumentException.class) public void cleartextRejected(){StudioRules.endpoint("http://example.org");}
    @Test(expected=IllegalArgumentException.class) public void credentialUrlRejected(){StudioRules.endpoint("https://u:p@example.org");}
    @Test(expected=IllegalArgumentException.class) public void queryRejected(){StudioRules.endpoint("https://example.org/?x=1");}
    @Test(expected=IllegalArgumentException.class) public void pathTraversalJob(){StudioRules.jobId("../jobs");}
    @Test public void uuid(){assertEquals("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",StudioRules.jobId("AAAAAAAA-AAAA-AAAA-AAAA-AAAAAAAAAAAA"));}
    @Test public void longFormats(){for(int s:new int[]{30,60,120})StudioRules.validate("Bir göl",false,"",s,true);}
    @Test(expected=IllegalArgumentException.class) public void shortReference(){StudioRules.validate("Göl",false,"",4,true);}
    @Test(expected=IllegalArgumentException.class) public void blankNarration(){StudioRules.validate("Göl",true," ",30,true);}
    @Test public void narrationLengthIgnored(){StudioRules.validate("Göl",true,"Merhaba",Double.NaN,true);}
    @Test public void voiceOptions(){assertEquals("ema",StudioRules.voice("tr",true));assertEquals("kokoro_female",StudioRules.voice("en",false));assertEquals("kokoro_male",StudioRules.voice("en",true));}
    @Test public void progressBounds(){assertEquals(0,StudioRules.progress(0,0));assertEquals(50,StudioRules.progress(2,4));assertEquals(100,StudioRules.progress(8,4));assertEquals(0,StudioRules.progress(-1,4));}
    @Test public void digestStable(){assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",StudioRules.hash("abc"));}
    @Test public void verifiesBeforeComplete(){assertNotEquals(StudioRules.status("completed"),StudioRules.status("reported_completed"));}
}
