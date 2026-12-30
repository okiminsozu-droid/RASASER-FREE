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
    @Test public void voiceOptions(){assertEquals("ema",StudioRules.voice("tr",false));assertEquals("kokoro_female",StudioRules.voice("en",false));assertEquals("kokoro_male",StudioRules.voice("en",true));}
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
    @Test public void unsupportedModesAreNeverSilentlyDowngraded(){
        StudioRules.checkCapabilities(0,1,0,true,0,0);
        StudioRules.checkCapabilities(0,1,0,true,1,1);
        StudioRules.checkCapabilities(0,1,0,false,0,1);
        for(int[] options:new int[][]{{1,1,0,0,0},{0,0,0,0,0},{0,1,1,0,0},{0,1,0,0,1}}){
            try{StudioRules.checkCapabilities(options[0],options[1],options[2],true,options[3],options[4]);fail("unsupported allowed");}catch(IllegalArgumentException expected){}
        }
    }
    @Test(expected=IllegalArgumentException.class) public void unavailableVoiceRejected(){StudioRules.voice("tr",true);}
    @Test public void noFakeProgress(){
        assertEquals(0,StudioRules.productionProgress("queued",5,5));
        assertEquals(-1,StudioRules.productionProgress("running",0,0));
        assertEquals(50,StudioRules.productionProgress("running",3,6));
        assertEquals(99,StudioRules.productionProgress("running",6,6));
        assertEquals(99,StudioRules.productionProgress("reported_completed",0,0));
        assertEquals(100,StudioRules.productionProgress("completed",0,0));
        assertEquals("",StudioRules.clean("null"));
        assertEquals("gpu_unavailable",StudioRules.clean("gpu_unavailable"));
    }
    @Test public void verifiedFileBytesOnly()throws Exception{
        byte[] b="verified fixture".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        String hash=StudioRules.hash("verified fixture");
        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
        MediaFiles.CountedHash a=MediaFiles.digest(new java.io.ByteArrayInputStream(b),out,b.length);
        assertTrue(MediaFiles.matches(a,b.length,hash));assertArrayEquals(b,out.toByteArray());
        assertFalse(MediaFiles.matches(a,b.length+1,hash));assertFalse(MediaFiles.matches(a,b.length,StudioRules.hash("wrong")));
        java.io.File dir=java.nio.file.Files.createTempDirectory("verified").toFile();
        try{
            java.io.File f=MediaFiles.importVerified(new java.io.ByteArrayInputStream(b),dir,"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",b.length,hash);
            assertEquals(hash,MediaFiles.sha256(f));
            try{MediaFiles.importVerified(new java.io.ByteArrayInputStream(b),dir,"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",b.length,StudioRules.hash("wrong"));fail("bad hash");}catch(java.io.IOException expected){}
            assertEquals(1,dir.listFiles().length);f.delete();
        }finally{dir.delete();}
    }
    @Test(expected=java.io.IOException.class) public void oversizedFileRejected()throws Exception{
        MediaFiles.digest(new java.io.ByteArrayInputStream(new byte[3]),null,2);
    }
}
