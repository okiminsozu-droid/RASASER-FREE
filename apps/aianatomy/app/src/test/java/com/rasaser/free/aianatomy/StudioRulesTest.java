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
    @Test public void promptPastePreservesLanguageAndLines(){assertEquals("Türkçe sahne\nPencere önünde çay",StudioRules.mergeText("Türkçe sahne",12,12,"\nPencere önünde çay",4000));}
    @Test public void promptPasteReplacesSelectionOnly(){assertEquals("Bir orman sahnesi",StudioRules.mergeText("Bir deniz sahnesi",4,9,"orman",4000));}
    @Test public void promptPasteWithoutSelectionAppends(){assertEquals("a\nb",StudioRules.mergeText("a",-1,-1,"\nb",4000));}
    @Test public void promptPasteStartAndReverseSelection(){assertEquals("baş XYZ son",StudioRules.mergeText("baş abc son",7,4,"XYZ",4000));}
    @Test(expected=IllegalArgumentException.class) public void pasteLimitRejectsWithoutTruncation(){StudioRules.mergeText("abc",3,3,"d",3);}
    @Test public void characterCounterCountsUnicode(){assertEquals(3,StudioRules.characters("A\uD83C\uDF05ç"));}
    @Test public void pasteKeepsSurrogatesIntact(){assertEquals("X\uD83C\uDF05yZ",StudioRules.mergeText("X\uD83C\uDF05Z",2,2,"y",10));assertEquals(4,StudioRules.pasteEdit("X\uD83C\uDF05Z",2,2,"y",10).cursor);}
}
