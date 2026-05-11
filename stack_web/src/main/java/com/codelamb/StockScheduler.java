package com.codelamb;

import com.codelamb.service.RssService;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
public class StockScheduler {

    @Resource
    private RssService rssService;

    @Scheduled(cron = "0/40 * * * * ?")
    public void getStockInfo() throws Exception {
        System.out.println("40秒钟刷新一次");
        rssService.displayRss();
        System.out.println("============================");
    }
}
