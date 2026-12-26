package com.abdulbaset.basetvideodownloader;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UrlRulesTest {

    @Test
    public void instagramLinks() {
        assertTrue(UrlRules.isInstagram("https://www.instagram.com/p/DhDdbM6Rbt3/"));
        assertTrue(UrlRules.isInstagram("https://instagram.com/reel/abc/"));
        assertTrue(UrlRules.isInstagram("http://instagram.com/tv/xyz"));
        assertTrue(UrlRules.isInstagram("instagram.com/p/DhDdbM6Rbt3/"));
        assertTrue(UrlRules.isInstagram("  https://WWW.Instagram.com/p/abc  "));
        assertTrue(UrlRules.isInstagram("https://m.instagram.com/p/abc"));
        assertTrue(UrlRules.isInstagram("https://l.instagram.com/?u=https%3A%2F%2Fwww.instagram.com%2Freel%2Fabc"));
        assertTrue(UrlRules.isInstagram("https://www.instagram.com/reel/abc/?igsh=MTZ1b2"));
    }

    @Test
    public void otherSites() {
        assertFalse(UrlRules.isInstagram("https://www.youtube.com/watch?v=aqz-KE-bpKQ"));
        assertFalse(UrlRules.isInstagram("https://youtu.be/aqz-KE-bpKQ"));
        assertFalse(UrlRules.isInstagram("https://www.tiktok.com/@user/video/123"));
        assertFalse(UrlRules.isInstagram("https://x.com/user/status/1"));
        assertFalse(UrlRules.isInstagram("https://twitter.com/user/status/1"));
        assertFalse(UrlRules.isInstagram("https://www.facebook.com/watch/?v=1"));
        assertFalse(UrlRules.isInstagram("https://download.samplelib.com/mp4/sample-5s.mp4"));
        // a CDN host is not Instagram: the decision is made on the link the user pasted
        assertFalse(UrlRules.isInstagram("https://scontent.cdninstagram.com/v/t50/abc.mp4"));
        assertFalse(UrlRules.isInstagram("https://instagram.fcai1-1.fna.fbcdn.net/v/abc.mp4"));
    }

    @Test
    public void lookalikesAndJunk() {
        assertFalse(UrlRules.isInstagram("https://instagram.com.evil.example/p/abc"));
        assertFalse(UrlRules.isInstagram("https://notinstagram.com/p/abc"));
        assertFalse(UrlRules.isInstagram("https://evil.example/?next=instagram.com/p/abc"));
        assertFalse(UrlRules.isInstagram(null));
        assertFalse(UrlRules.isInstagram(""));
        assertFalse(UrlRules.isInstagram("   "));
        assertFalse(UrlRules.isInstagram("not a url"));
    }
}
