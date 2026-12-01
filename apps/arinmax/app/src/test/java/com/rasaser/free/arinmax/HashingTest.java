package com.rasaser.free.arinmax;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.ByteArrayInputStream;
import java.util.concurrent.CancellationException;
public class HashingTest {
 @Test public void knownDigest() throws Exception {assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",Hashing.sha256(new ByteArrayInputStream(new byte[]{97,98,99}),()->false));}
 @Test public void distinctContent() throws Exception {assertNotEquals(Hashing.sha256(new ByteArrayInputStream(new byte[]{1,2}),()->false),Hashing.sha256(new ByteArrayInputStream(new byte[]{2,1}),()->false));}
 @Test(expected=CancellationException.class) public void cancellation() throws Exception {Hashing.sha256(new ByteArrayInputStream(new byte[]{1}),()->true);}
}
