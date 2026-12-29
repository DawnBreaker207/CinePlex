package com.dawn.common.core.constant;

public final class LogConstant {

    private LogConstant() {
    }

    public static final class Action {
        public static final String CREATE_USER = "CREATE_USER";
        public static final String UPDATE_INFO = "UPDATE_INFO";
        public static final String UPDATE_STATUS = "UPDATE_STATUS";
        public static final String UPDATE_ROLE = "UPDATE_ROLE";
        public static final String REACTIVATE_USER = "REACTIVATE_USER";
        public static final String LOGIN_SUCCESS = "LOGIN_SUCCESS";
        public static final String LOGIN_FAILED = "LOGIN_FAILED";
        public static final String LOGOUT = "LOGOUT";
        public static final String VOUCHER_CREATE = "VOUCHER_CREATE";
        public static final String VOUCHER_UPDATE = "VOUCHER_UPDATE";
        public static final String VOUCHER_DELETE = "VOUCHER_DELETE";
        public static final String ARTICLE_CREATE = "ARTICLE_CREATE";
        public static final String ARTICLE_UPDATE = "ARTICLE_UPDATE";
        public static final String ARTICLE_DELETE = "ARTICLE_DELETE";
        public static final String CHECK_IN = "CHECK_IN";
        public static final String COUNTER_SALE = "COUNTER_SALE";
        public static final String TICKET_COLLECT = "TICKET_COLLECT";
        public static final String COMBO_CREATE = "COMBO_CREATE";
        public static final String COMBO_UPDATE = "COMBO_UPDATE";
        public static final String COMBO_STATUS_UPDATE = "COMBO_STATUS_UPDATE";
        public static final String COMBO_COUNTER_SALE = "COMBO_COUNTER_SALE";
        public static final String COMBO_COLLECT = "COMBO_COLLECT";
        public static final String CAMPAIGN_CREATE = "CAMPAIGN_CREATE";
        public static final String CAMPAIGN_UPDATE = "CAMPAIGN_UPDATE";
        public static final String CAMPAIGN_DELETE = "CAMPAIGN_DELETE";
        public static final String PRICING_BASE_UPDATE = "PRICING_BASE_UPDATE";
        public static final String PRICING_RULE_CREATE = "PRICING_RULE_CREATE";
        public static final String PRICING_RULE_UPDATE = "PRICING_RULE_UPDATE";
        public static final String PRICING_RULE_DELETE = "PRICING_RULE_DELETE";

        private Action() {
        }
    }

    public static final class Entity {
        public static final String USER = "USER";
        public static final String VOUCHER = "VOUCHER";
        public static final String ARTICLE = "ARTICLE";
        public static final String RESERVATION = "RESERVATION";
        public static final String COMBO = "COMBO";
        public static final String COMBO_ORDER = "COMBO_ORDER";
        public static final String CAMPAIGN = "CAMPAIGN";
        public static final String PRICING_RULE = "PRICING_RULE";
        public static final String SEAT_BASE_PRICE = "SEAT_BASE_PRICE";

        private Entity() {
        }
    }

    public static final class Status {
        public static final String SUCCESS = "SUCCESS";
        public static final String FAILED = "FAILED";

        private Status() {
        }
    }
}