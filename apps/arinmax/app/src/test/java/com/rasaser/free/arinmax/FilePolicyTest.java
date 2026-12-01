package com.rasaser.free.arinmax;
import org.junit.Test;
import static org.junit.Assert.*;
public class FilePolicyTest {
 @Test public void names(){assertTrue(FilePolicy.safeName("rapor.pdf"));assertFalse(FilePolicy.safeName("../a"));assertFalse(FilePolicy.safeName("a/b"));assertFalse(FilePolicy.safeName("a\\b"));assertFalse(FilePolicy.safeName(" a"));assertFalse(FilePolicy.safeName("a\n"));}
 @Test public void archive(){assertEquals("001_file",FilePolicy.archiveName("..",1));assertEquals("002_a.pdf",FilePolicy.archiveName("a.pdf",2));assertTrue(FilePolicy.safeName(FilePolicy.archiveName("../a",1)));}
 @Test public void volume(){assertEquals("primary:Documents",FilePolicy.parentId("primary:Documents/a"));assertEquals("primary:",FilePolicy.parentId("primary:a"));assertTrue(FilePolicy.sameVolume("primary:a","primary:b"));assertFalse(FilePolicy.sameVolume("primary:a","ABCD:b"));}
}
