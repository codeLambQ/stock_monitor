package com.codelamb.service;

import com.rometools.rome.feed.synd.SyndEntry;

import java.util.List;

public interface RssService {

    public  void disableSslVerification();

    public List<SyndEntry> fetchRssReed(String rssUrl) throws Exception;

    public void displayRss() throws Exception;
}
