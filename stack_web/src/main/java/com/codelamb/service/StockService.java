package com.codelamb.service;

import com.codelamb.entity.USStockRss;

import java.time.LocalDateTime;

public interface StockService {
    public void saveStock(USStockRss usStockRss);

    public Boolean isStockNewsExist(String stockCode, String link);

    public Long getStockUnusualCounts(USStockRss stockNews, LocalDateTime startDate, LocalDateTime endDate);

}
