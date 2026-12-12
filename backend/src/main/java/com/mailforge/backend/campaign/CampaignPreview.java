package com.mailforge.backend.campaign;

/** HTML письма из снимка шаблона, зафиксированного в кампании (а не из текущей версии шаблона). */
public record CampaignPreview(long campaignId, int templateVersionNo, String htmlBody) { }
