package com.gatel.app.models;

public record LocationPoint(double latitude, double longitude, float accuracy, long time, long elapsedNanos, long segment) { }