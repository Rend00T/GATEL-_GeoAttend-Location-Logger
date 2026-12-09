import {epoch} from "./http.js";
import type {Attendance, User, Activity, AttendanceEvidence, SensorSnapshot, LocationLog} from "./generated/client/client.js";

export function attendanceRow(row:Attendance & {user:Pick<User,"identifier"|"name">}) {
  const {user,...rest}=row;
  return {...rest,identifier:user.identifier,worker:user.name,start:epoch(row.start),end:epoch(row.end),
    duration:row.end?Math.max(0,Math.floor((epoch(row.end)-epoch(row.start))/1000)):0,
    trackingStart:epoch(row.trackingStart),trackingElapsed:0,trackingSource:row.source};
}
export function activityRow(row:Activity & {attendance:{location:string}}) {
  return {id:row.id,attendanceId:row.attendanceId,title:row.title,category:row.category,description:row.description,
    photo:row.mediaId??"",location:row.attendance.location,created:epoch(row.created),photoAddedAt:epoch(row.photoAddedAt),
    latitude:row.latitude,longitude:row.longitude,locationTime:epoch(row.locationTime),updatedAt:epoch(row.updatedAt)};
}
export const evidenceRow=(row:AttendanceEvidence)=>({
  ...row,photoId:row.mediaId,photoCapturedAt:epoch(row.photoCapturedAt),valid:true,
  gpsMeasuredAt:epoch(row.gpsMeasuredAt),inferenceAt:epoch(row.inferenceAt)
});
export const sensorRow=(evidenceType:string,row:SensorSnapshot)=>({evidenceType,
  snapshot:{...row,recordedAt:epoch(row.recordedAt),elapsedNanos:0,sequence:0}});
export const routeRow=(row:LocationLog)=>({...row,time:epoch(row.time),elapsedNanos:0});

export function csvCell(value: unknown) {
  const text=String(value??"");
  const safe=/^[\s\u0000-\u001f]*[=+@-]/.test(text) || /^[\t\r\n]/.test(text) ? "'"+text : text;
  return '"'+safe.replaceAll('"','""')+'"';
}
