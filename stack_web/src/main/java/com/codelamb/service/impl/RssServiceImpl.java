package com.codelamb.service.impl;

import cn.hutool.json.JSONUtil;
import com.codelamb.entity.BaiduTransEntity;
import com.codelamb.entity.USStockMsg;
import com.codelamb.entity.USStockRss;
import com.codelamb.eunms.StockTag;
import com.codelamb.service.RssService;
import com.codelamb.service.StockService;
import com.codelamb.utils.DingTalkApi;
import com.codelamb.utils.GMTDateConverter;
import com.codelamb.utils.StockTitanCrawler;
import com.codelamb.utils.TransApi;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.feed.synd.SyndFeed;
import com.rometools.rome.io.SyndFeedInput;
import com.rometools.rome.io.XmlReader;
import jakarta.annotation.Resource;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import javax.net.ssl.*;
import java.net.URL;
import java.security.cert.X509Certificate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Service
public class RssServiceImpl implements RssService {
    public static final String RSS_URL = "https://www.stocktitan.net/rss";

    @Resource
    private StockService stockService;

    @Resource
    private TransApi transApi;

    @Resource
    private DingTalkApi dingTalkApi;

    @Override
    public void disableSslVerification() {
        try {
            TrustManager[] trustAllCerts = new TrustManager[]{
                    new X509TrustManager() {
                        public X509Certificate[] getAcceptedIssuers() {
                            return null;
                        }

                        public void checkClientTrusted(X509Certificate[] certs, String authType) {
                        }

                        public void checkServerTrusted(X509Certificate[] certs, String authType) {
                        }
                    }
            };

            SSLContext sc = SSLContext.getInstance("SSL");
            sc.init(null, trustAllCerts, new java.security.SecureRandom());
            HttpsURLConnection.setDefaultSSLSocketFactory(sc.getSocketFactory());

            HostnameVerifier allHostsValid = (hostname, session) -> true;
            HttpsURLConnection.setDefaultHostnameVerifier(allHostsValid);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public List<SyndEntry> fetchRssReed(String rssUrl) throws Exception {
        disableSslVerification();
        URL url = new URL(rssUrl);
        SyndFeedInput input = new SyndFeedInput();
        SyndFeed feed = input.build(new XmlReader(url));
        return feed.getEntries();
    }

    @Override
    public void displayRss() throws Exception {
        List<USStockMsg> stockMsgList = new ArrayList<>();
        List<SyndEntry> rssList = this.fetchRssReed(RSS_URL);

        if (rssList == null || rssList.isEmpty()) {
            System.out.println("RSS 没有获取到数据");
            return;
        }
        for (SyndEntry entry : rssList) {
            USStockRss stockNew = new USStockRss();
            String title = entry.getTitle();
            // 获取标题
            String stockTitle = getTitle(title);
            stockNew.setTitle(stockTitle);
            // 获取代码
            String stockCode = getStockCode(title);
            stockNew.setStockCode(stockCode);

            // 获取link
            String link = entry.getLink();
            stockNew.setLink(link);

            Date date = entry.getPublishedDate();
            LocalDateTime gmtDate = GMTDateConverter.convertGmt(date);
            stockNew.setPubDateGmt(gmtDate);

            stockNew.setPubDateBj(GMTDateConverter.convertGmtToBeijing(date));

            if (stockService.isStockNewsExist(stockCode, entry.getLink())) {
                System.out.println("股票代码为【" + stockCode + "】的已存在，跳过。。。");
                continue;
            }

            try {
                List<String> tags = StockTitanCrawler.getTags(stockTitle);
                stockNew.setTags(getTagsZh(tags));
            } catch (Exception e) {
//                throw new RuntimeException(e);
                stockNew.setTags("");
            }

            // TODO 使用百度翻译api翻译标题
            String finalTitleZh = "";

            String result = transApi.getTransResult(stockTitle, "en", "zh");
            BaiduTransEntity transEntity = JSONUtil.toBean(result, BaiduTransEntity.class);
            if (transEntity != null) {
                List<BaiduTransEntity.TransResult> transResultList = transEntity.getTrans_result();
                if (transResultList == null || transResultList.isEmpty() || transResultList.size() <= 0) {
                    continue;
                }
                finalTitleZh = transResultList.get(0).getDst();
            }
            stockNew.setTitleZh(finalTitleZh);

            // 将数据存储到数据库
            stockService.saveStock(stockNew);
//            System.out.println(stockNew.toString());

            USStockMsg stockMsg = new USStockMsg();
            BeanUtils.copyProperties(stockNew, stockMsg);

            stockMsg.setPubDateBj(GMTDateConverter.getBeijingTime(date));

            Long counts24Hour = stockService.getStockUnusualCounts(stockNew,
                    GMTDateConverter.minus24Hour(gmtDate),
                    GMTDateConverter.plus1Minute(gmtDate));
            Long counts3Day = stockService.getStockUnusualCounts(stockNew,
                    GMTDateConverter.minus3Day(gmtDate),
                    GMTDateConverter.plus1Minute(gmtDate));
            Long counts1Week = stockService.getStockUnusualCounts(stockNew,
                    GMTDateConverter.minus1Week(gmtDate),
                    GMTDateConverter.plus1Minute(gmtDate));
            stockMsg.setCounts24Hour(counts24Hour.intValue());
            stockMsg.setCounts3Day(counts3Day.intValue());
            stockMsg.setCounts1Week(counts1Week.intValue());

            System.out.println(stockMsg.toString());

            stockMsgList.add(stockMsg);

            if (stockMsgList.size() >= 10) {
                dingTalkApi.sendTextMessage(dingTalkApi.formatStockInfoFromList(stockMsgList));
                stockMsgList.clear();
            }
        }

        if (!stockMsgList.isEmpty()) {
            dingTalkApi.sendTextMessage(dingTalkApi.formatStockInfoFromList(stockMsgList));
        }

    }

    // 取出标题
    private String getTitle(String title) {
        String[] titleArr = title.split("\\|");
        return titleArr[0].trim();
    }

    // 取出股票代码
    private String getStockCode(String title) {
        String[] stockArr = title.split("\\|");
        String[] stockCodeArr = stockArr[stockArr.length - 1].split("Stock News");
        return stockCodeArr[0].trim();
    }

    private String getTagsZh(List<String> tagsList) {
        String tagStr = "";
        for (int i = 0; i < tagsList.size(); i++) {
            String tag = tagsList.get(i);
            tagStr += StockTag.getTagValue(tag);

            if (i < tagsList.size() - 1) {
                tagStr += ", ";
            }
        }
        return tagStr;
    }
}
