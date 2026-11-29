package com.modernsmbsync.data.model;

public enum LogSeverity {
    INFO,
    WARNING,
    ERROR,
    CRITICAL;
    
    public String getDisplayName() {
        switch (this) {
            case INFO:
                return "Info";
            case WARNING:
                return "Warning";
            case ERROR:
                return "Error";
            case CRITICAL:
                return "Critical";
            default:
                throw new IllegalStateException("Unexpected value: " + this);
        }
    }
    
    public int getColor() {
        switch (this) {
            case INFO:
                return 0xFF4CAF50;
            case WARNING:
                return 0xFFFFA726;
            case ERROR:
                return 0xFFEF5350;
            case CRITICAL:
                return 0xFFB71C1C;
            default:
                throw new IllegalStateException("Unexpected value: " + this);
        }
    }
}
