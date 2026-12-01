package com.rasaser.free.arinmax;
import org.junit.Test;
import static org.junit.Assert.*;
public class CleanClassifierTest {
 @Test public void reviewHints(){
  assertEquals(CleanClassifier.Kind.TEMPORARY,CleanClassifier.classify("a.TMP",1));
  assertEquals(CleanClassifier.Kind.LOG,CleanClassifier.classify("a.log",8));
  assertEquals(CleanClassifier.Kind.APK,CleanClassifier.classify("old.apk",2));
  assertEquals(CleanClassifier.Kind.LARGE,CleanClassifier.classify("movie.mp4",100L*1024*1024));
  assertEquals(CleanClassifier.Kind.OTHER,CleanClassifier.classify("important.pdf",1024));
  assertEquals(CleanClassifier.Kind.OTHER,CleanClassifier.classify("tmp.jpg",0));
 }
}
