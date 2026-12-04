package com.gatel.app.models;

public record AttendanceEvidence(String type,String gpsSource,String cameraSource,String faceSource,
                                 String photoId,long photoCapturedAt,int faceCount,boolean valid,
                                 Double latitude,Double longitude,double distance,Double accuracy) { }