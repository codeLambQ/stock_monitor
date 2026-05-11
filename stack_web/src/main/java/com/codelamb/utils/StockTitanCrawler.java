package com.codelamb.utils;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import javax.net.ssl.*;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class StockTitanCrawler {

    private static final String URL = "https://www.stocktitan.net/news/live.html";

    public static void main(String[] args) throws Exception {
        String targetTitle = "The Moment Recycled Plastic Becomes the Cheaper Choice";
        List<String> tags = getTags(targetTitle);
        System.out.println(tags);
    }

    public static List<String> getTags(String title) throws Exception {
        // 修复空指针：正确的信任管理器（不返回null）
        X509TrustManager trustManager = new X509TrustManager() {
            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0]; // 这里修复空指针！
            }

            @Override
            public void checkClientTrusted(X509Certificate[] certs, String authType) {}

            @Override
            public void checkServerTrusted(X509Certificate[] certs, String authType) {}
        };

        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(null, new TrustManager[]{trustManager}, new SecureRandom());

        // 终极反爬客户端
        OkHttpClient client = new OkHttpClient.Builder()
                .sslSocketFactory(sslContext.getSocketFactory(), trustManager)
                .hostnameVerifier((hostname, session) -> true)
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build();

        // 真实浏览器请求头（100%过403）
        Request request = new Request.Builder()
                .url(URL)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36")
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/webp,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Referer", "https://www.stocktitan.net/")
                .header("Connection", "keep-alive")
                .header("Upgrade-Insecure-Requests", "1")
                .get()
                .build();

        try (Response response = client.newCall(request).execute()) {
            String html = response.body().string();
            Document doc = Jsoup.parse(html);
            return extractTagsByTitle(doc, title);
        }
    }

    private static List<String> extractTagsByTitle(Document doc, String title) {
        List<String> result = new ArrayList<>();
        Elements titleElements = doc.select("a.feed-link");

        for (Element titleEl : titleElements) {
            if (title.equals(titleEl.text())) {
                Element newsRow = titleEl.closest("div.news-row");
                if (newsRow == null) continue;

                Elements tagElements = newsRow.select("div[name=tags] span.badge");
                for (Element tag : tagElements) {
                    result.add(tag.text().trim());
                }
                break;
            }
        }
        return result;
    }
}