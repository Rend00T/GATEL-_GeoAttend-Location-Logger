import express, {type Request, type Response} from "express";
import helmet from "helmet";
import multer from "multer";
import {access,unlink} from "node:fs/promises";
import {constants} from "node:fs";
import {join} from "node:path";
import {z} from "zod";
import {authentication, type Actor} from "./auth.js";
import {type Config} from "./config.js";
import {type Db, type Tx, lock} from "./db.js";
import {coords, distance, fix, jpeg, photoLimit, publish, submission, timestamp, validate} from "./evidence.js";
import {Failure, digest, epoch, forbidden, id, missing, pagination, reject} from "./http.js";
import {activityRow, attendanceRow, csvCell, evidenceRow, routeRow, sensorRow} from "./presentation.js";

const userFields={identifier:true,name:true} as const;
const ownerOnly=(actor:Actor)=>actor.role==="ADMIN"?{}:{userId:actor.id};
const checkAdmin=(actor:Actor)=>{if(actor.role!=="ADMIN") forbidden();};
const checkWorker=(actor:Actor)=>{if(actor.role!=="WORKER") forbidden();};
const time=z.string().regex(/^([01]\d|2[0-3]):[0-5]\d$/);
const siteInput=coords.extend({name:z.string().trim().min(2).max(100),address:z.string().trim().min(2).max(250),
  radius:z.number().int().min(20).max(500),arrival:time,departure:time,tolerance:z.number().int().min(0).max(180)});
const activityInput=z.object({title:z.string().trim().min(1).max(100),category:z.string().trim().min(1).max(60),
  description:z.string().trim().min(1).max(2000),location:fix.optional(),photoAddedAt:timestamp.optional()});
const routeInput=z.object({points:z.array(fix.extend({pointId:z.uuid(),segment:z.number().int().positive(),
  sequence:z.number().int().positive().max(2147483647)})).min(1).max(50)});
const reportDate=z.union([z.string().regex(/^\d{1,15}$/).transform(Number),z.iso.datetime()]).pipe(z.coerce.date());
const reportFilter=pagination.extend({status:z.enum(["IN_PROGRESS","COMPLETED","CANCELLED"]).optional(),
  from:reportDate.optional(),to:reportDate.optional(),search:z.string().trim().max(100).optional(),
  punctuality:z.enum(["ON_TIME","LATE","UNKNOWN"]).optional(),workerId:id.optional()});

function punctuality(now:Date,arrival:string,tolerance:number) {
  const jakarta=new Date(now.getTime()+7*3600000);
  const [hour,minute]=arrival.split(":").map(Number);
  return jakarta.getUTCHours()*60+jakarta.getUTCMinutes()>hour*60+minute+tolerance?"LATE":"ON_TIME";
}
function jsonPart(req:Request) {
  if (!req.is("multipart/form-data")) return req.body;
  try {return JSON.parse(z.string().max(16000).parse(req.body?.metadata));}
  catch {return reject(400,"INVALID_METADATA","Metadata permintaan tidak valid.");}
}
function trackingSeconds(row:{tracking:string;trackingStart:Date|null;tracked:number},now:Date) {
  return row.tracked+(row.tracking==="running" && row.trackingStart
    ? Math.max(0,Math.floor((+now-+row.trackingStart)/1000)):0);
}

export function app(db:Db,cfg:Config) {
  const server=express();
  server.disable("x-powered-by");
  server.use(helmet());
  server.use(express.json({limit:"64kb"}));
  const api=express.Router();
  server.use("/api/v1",api);
  const auth=authentication(db,cfg);
  const upload=multer({limits:{fileSize:photoLimit,files:1,fields:1,fieldSize:16000}});
  api.get("/health",(_req,res)=>{res.json({ok:true});});
  api.get("/ready",async (_req,res)=>{
    try {await db.$queryRaw`SELECT 1`; await access(cfg.MEDIA_DIR,constants.R_OK|constants.W_OK);res.json({ok:true});}
    catch {res.status(503).json({error:{code:"NOT_READY",message:"Server belum siap."}});}
  });
  api.use(auth.routes);
  api.use(async (req,res,next)=>{res.locals.actor=await auth.actor(req);next();});
  const actor=(res:Response)=>res.locals.actor as Actor;
  const readAttendance=async (res:Response,attendanceId:number)=>{
    const row=await db.attendance.findFirst({where:{id:attendanceId,...ownerOnly(actor(res))},
      include:{user:{select:userFields}}});
    return row??missing();
  };
  const writeAttendance=async (tx:Tx,userId:number,attendanceId:number)=>{
    const row=await tx.attendance.findFirst({where:{id:attendanceId,userId,status:"IN_PROGRESS"}});
    return row??reject(409,"ATTENDANCE_CLOSED","Tidak ada presensi aktif untuk operasi ini.");
  };

  api.get("/locations",async (_req,res)=>{
    const rows=await db.location.findMany({where:actor(res).role==="WORKER"?{active:true,confirmed:true}:{},orderBy:{id:"asc"}});
    res.json(rows);
  });
  api.get("/locations/:id",async (req,res)=>{
    const row=await db.location.findFirst({where:{id:id.parse(req.params.id),
      ...(actor(res).role==="WORKER"?{active:true,confirmed:true}:{})}});
    res.json(row??missing());
  });
  api.post("/locations",async (req,res)=>{
    checkAdmin(actor(res));
    res.status(201).json(await db.location.create({data:siteInput.parse(req.body)}));
  });
  api.patch("/locations/:id",async (req,res)=>{
    checkAdmin(actor(res));
    const locationId=id.parse(req.params.id);
    const changes=siteInput.partial().parse(req.body);
    const coordinatesChanged=changes.latitude!==undefined || changes.longitude!==undefined;
    res.json(await db.location.update({where:{id:locationId},data:{...changes,
      ...(coordinatesChanged?{confirmed:false,confirmedBy:null,confirmedAt:null}:{})}}));
  });
  api.post("/locations/:id/confirm",async (req,res)=>{
    checkAdmin(actor(res));
    const locationId=id.parse(req.params.id);
    const coordinates=coords.parse(req.body);
    const result=await db.location.updateMany({where:{id:locationId,...coordinates},data:
      {confirmed:true,confirmedBy:actor(res).id,confirmedAt:new Date()}});
    if (result.count!==1) reject(409,"LOCATION_CHANGED","Koordinat lokasi telah berubah.");
    res.json(await db.location.findUniqueOrThrow({where:{id:locationId}}));
  });
  api.patch("/locations/:id/status",async (req,res)=>{
    checkAdmin(actor(res));
    const data=z.object({active:z.boolean()}).parse(req.body);
    res.json(await db.location.update({where:{id:id.parse(req.params.id)},data}));
  });

  api.get("/operations/:id",async (req,res)=>{
    const row=await db.operation.findUnique({where:{userId_operationId:{userId:actor(res).id,operationId:z.uuid().parse(req.params.id)}}});
    if (!row?.attendanceId) return missing();
    res.json({attendanceId:row.attendanceId});
  });
  async function confirm(req:Request,res:Response,checkout:boolean) {
    const user=actor(res);
    checkWorker(user);
    const input=submission.parse(jsonPart(req));
    const sessionId=checkout?id.parse(req.params.id):undefined;
    if (sessionId!==input.sessionId) reject(422,"ATTEMPT_MISMATCH","Sesi tidak cocok dengan permintaan.");
    const action=checkout?"CHECK_OUT":"CHECK_IN";
    const fingerprint=digest(JSON.stringify({action,input}));
    const image=await jpeg(req.file,input.sha256);
    const result=await db.$transaction(async tx=>{
      await lock(tx,"worker-attendance",user.id);
      const key={userId:user.id,operationId:input.operationId};
      const previous=await tx.operation.findUnique({where:{userId_operationId:key}});
      if (previous) {
        if (previous.fingerprint!==fingerprint) return reject(409,"OPERATION_CONFLICT","ID operasi telah digunakan.");
        return {attendanceId:previous.attendanceId,replayed:true};
      }
      const now=new Date();
      const current=checkout?await writeAttendance(tx,user.id,sessionId!):null;
      const site=current ?? await tx.location.findFirst({where:{id:input.locationId,active:true,confirmed:true}});
      if (!site || current && current.locationId!==input.locationId)
        return reject(422,"LOCATION_UNAVAILABLE","Lokasi presensi tidak tersedia.");
      if (!checkout && await tx.attendance.findFirst({where:{userId:user.id,status:"IN_PROGRESS"}}))
        return reject(409,"ATTENDANCE_ACTIVE","Presensi masih aktif.");
      if (current && current.source!==input.gpsSource)
        return reject(422,"SOURCE_MISMATCH","Sumber lokasi checkout tidak cocok.");
      if (current && await tx.attendanceEvidence.findFirst({where:{attendanceId:current.id,
        type:"CHECK_IN",photoCapturedAt:{gte:new Date(input.capturedAt)}}}))
        return reject(422,"CAPTURE_EXPIRED","Checkout membutuhkan foto baru.");
      const meters=validate(input,site,cfg.ALLOW_SIMULATION==="true",+now);
      const photo=await publish(cfg.MEDIA_DIR,image);
      await tx.media.create({data:photo});
      const attendance=current?await tx.attendance.update({where:{id:current.id},data:{
        end:now,status:"COMPLETED",tracking:"stopped",trackingStart:null,tracked:trackingSeconds(current,now)
      }}):await tx.attendance.create({data:{userId:user.id,locationId:input.locationId,location:"name" in site?site.name:site.location,
        latitude:site.latitude,longitude:site.longitude,radius:site.radius,
        schedule:"arrival" in site?site.arrival+"–"+site.departure:site.schedule,
        punctuality:"arrival" in site?punctuality(now,site.arrival,site.tolerance):"UNKNOWN",source:input.gpsSource}});
      await tx.attendanceEvidence.create({data:{attendanceId:attendance.id,type:action,
        attemptId:input.attemptId,captureId:input.captureId,mediaId:photo.id,
        gpsSource:input.gpsSource,cameraSource:input.cameraSource,faceSource:input.faceSource,
        latitude:input.gps.latitude,longitude:input.gps.longitude,accuracy:input.gps.accuracy,distance:meters,
        gpsMeasuredAt:new Date(input.gps.time),faceCount:input.faceCount,
        photoCapturedAt:new Date(input.capturedAt),inferenceAt:new Date(input.inferenceAt),
        sensors:{create:input.sensors.map(sensor=>({...sensor,recordedAt:new Date(sensor.recordedAt)}))}}});
      await tx.operation.create({data:{...key,action,fingerprint,attendanceId:attendance.id}});
      return {attendanceId:attendance.id,replayed:false};
    });
    res.status(result.replayed?200:201).json(result);
  }
  api.post("/attendances/check-in",upload.single("photo"),(req,res)=>confirm(req,res,false));
  api.post("/attendances/:id/check-out",upload.single("photo"),(req,res)=>confirm(req,res,true));
  api.get("/attendances/active",async (_req,res)=>{
    const row=await db.attendance.findFirst({where:{userId:actor(res).id,status:"IN_PROGRESS"},include:{user:{select:userFields}}});
    res.json(row?attendanceRow(row):null);
  });
  async function report(req:Request,res:Response) {
    const {limit,offset,status,from,to,search,punctuality,workerId}=reportFilter.parse(req.query);
    if (from && to && from>to) reject(422,"INVALID_PERIOD","Periode laporan tidak valid.");
    const viewer=actor(res);
    if(workerId!==undefined) checkAdmin(viewer);
    const where={...ownerOnly(viewer),...(workerId!==undefined?{userId:workerId}:{}),status,punctuality,start:{gte:from,lte:to},
      ...(search?{OR:[{location:{contains:search,mode:"insensitive" as const}},
        {user:{name:{contains:search,mode:"insensitive" as const}}}]}:{})};
    return {where,limit,offset};
  }
  api.get(["/attendances","/reports/attendance"],async (req,res)=>{
    const {where,limit,offset}=await report(req,res);
    const rows=await db.attendance.findMany({where,skip:offset,take:limit,orderBy:[{start:"desc"},{id:"desc"}],
      include:{user:{select:userFields}}});
    res.json(rows.map(attendanceRow));
  });
  api.get("/attendances/:id",async (req,res)=>{res.json(attendanceRow(await readAttendance(res,id.parse(req.params.id))));});
  api.delete("/attendances/:id",async (req,res)=>{
    checkAdmin(actor(res));
    const attendanceId=id.parse(req.params.id);
    const removedMedia=await db.$transaction(async tx=>{
      const owner=await tx.attendance.findUnique({where:{id:attendanceId},select:{userId:true}});
      if (!owner) return missing();
      await lock(tx,"worker-attendance",owner.userId);
      const row=await tx.attendance.findUnique({where:{id:attendanceId},
        include:{evidence:{select:{id:true,mediaId:true}},activities:{select:{mediaId:true}}}});
      if (!row) return missing();
      if (row.status==="IN_PROGRESS") reject(409,"ATTENDANCE_ACTIVE","Presensi yang sedang berlangsung tidak dapat dihapus.");
      const mediaIds=[...new Set([...row.evidence.map(item=>item.mediaId),
        ...row.activities.map(item=>item.mediaId)].filter((mediaId):mediaId is string=>mediaId!==null))];
      const evidenceIds=row.evidence.map(item=>item.id);
      if (evidenceIds.length) await tx.sensorSnapshot.deleteMany({where:{evidenceId:{in:evidenceIds}}});
      await tx.attendanceEvidence.deleteMany({where:{attendanceId}});
      await tx.activity.deleteMany({where:{attendanceId}});
      await tx.locationLog.deleteMany({where:{attendanceId}});
      await tx.attendance.delete({where:{id:attendanceId}});
      if (mediaIds.length) await tx.media.deleteMany({where:{id:{in:mediaIds}}});
      return mediaIds;
    });
    for (const mediaId of removedMedia) {
      await unlink(join(cfg.MEDIA_DIR,mediaId+".jpg")).catch((failure:NodeJS.ErrnoException)=>{
        if (failure.code!=="ENOENT") console.error("Could not remove deleted attendance photo.",failure);
      });
    }
    res.sendStatus(204);
  });
  api.get("/attendances/:id/evidence",async (req,res)=>{
    const row=await readAttendance(res,id.parse(req.params.id));
    const evidence=await db.attendanceEvidence.findMany({where:{attendanceId:row.id},include:{sensors:true},orderBy:{id:"asc"}});
    res.json({evidence:evidence.map(({sensors:_,...entry})=>evidenceRow(entry)),
      sensors:evidence.flatMap(entry=>entry.sensors.map(sensor=>sensorRow(entry.type,sensor)))});
  });
  api.get("/media/:id",async (req,res)=>{
    const mediaId=z.uuid().parse(req.params.id);
    const row=await db.media.findUnique({where:{id:mediaId},include:{
      evidence:{include:{attendance:true}},activity:{include:{attendance:true}},profile:{select:{id:true}}}});
    const owner=row?.evidence?.attendance.userId??row?.activity?.attendance.userId??row?.profile?.id;
    if (!owner || (actor(res).role!=="ADMIN" && actor(res).id!==owner)) return missing();
    res.set({"Cache-Control":"private, no-store","Content-Type":"image/jpeg"});
    res.sendFile(mediaId+".jpg",{root:cfg.MEDIA_DIR,dotfiles:"allow"});
  });

  api.get("/activities",async (req,res)=>{
    const {limit,offset}=pagination.parse(req.query);
    const rows=await db.activity.findMany({where:{attendance:ownerOnly(actor(res))},include:{attendance:true},
      skip:offset,take:limit,orderBy:[{created:"desc"},{id:"desc"}]});
    res.json(rows.map(activityRow));
  });
  api.get("/activities/:id",async (req,res)=>{
    const row=await db.activity.findFirst({where:{id:id.parse(req.params.id),attendance:ownerOnly(actor(res))},include:{attendance:true}});
    res.json(row?activityRow(row):missing());
  });
  async function activityWrite(req:Request,res:Response,editing:boolean) {
    const user=actor(res);
    checkWorker(user);
    const data=activityInput.parse(jsonPart(req));
    const gps=data.location;
    if (gps && (gps.mock || Math.abs(gps.time-Date.now())>30000))
      reject(422,"GPS_INVALID","Lokasi aktivitas tidak berlaku.");
    const image=req.file?await jpeg(req.file):null;
    const row=await db.$transaction(async tx=>{
      await lock(tx,"worker-attendance",user.id);
      const open=await tx.attendance.findFirst({where:{userId:user.id,status:"IN_PROGRESS"}});
      if (!open) return reject(409,"ATTENDANCE_CLOSED","Aktivitas memerlukan presensi aktif.");
      const activityId=editing?id.parse(req.params.id):null;
      if (activityId && !await tx.activity.findFirst({where:{id:activityId,attendanceId:open.id}})) return missing();
      let mediaId:string|undefined;
      if (image) mediaId=(await tx.media.create({data:await publish(cfg.MEDIA_DIR,image)})).id;
      const change={title:data.title,category:data.category,description:data.description,
        latitude:gps?.latitude,longitude:gps?.longitude,locationTime:gps?new Date(gps.time):undefined,mediaId,
        photoAddedAt:data.photoAddedAt?new Date(data.photoAddedAt):image?new Date():undefined};
      return activityId?tx.activity.update({where:{id:activityId},data:change,include:{attendance:true}})
        :tx.activity.create({data:{...change,attendanceId:open.id},include:{attendance:true}});
    });
    res.status(editing?200:201).json(activityRow(row));
  }
  api.post("/activities",upload.single("photo"),(req,res)=>activityWrite(req,res,false));
  api.patch("/activities/:id",upload.single("photo"),(req,res)=>activityWrite(req,res,true));
  api.delete("/activities/:id",async (req,res)=>{
    const user=actor(res);
    checkWorker(user);
    await db.$transaction(async tx=>{
      await lock(tx,"worker-attendance",user.id);
      const result=await tx.activity.deleteMany({where:{id:id.parse(req.params.id),
        attendance:{userId:user.id,status:"IN_PROGRESS"}}});
      if (result.count!==1) missing();
    });
    res.sendStatus(204);
  });

  api.post("/attendances/:id/tracking/:action",async (req,res)=>{
    const user=actor(res);
    checkWorker(user);
    const attendanceId=id.parse(req.params.id);
    const action=z.enum(["start","resume","pause","stop"]).parse(req.params.action);
    const interval=z.object({interval:z.union([z.literal(5),z.literal(10),z.literal(30)]).optional()}).parse(req.body??{}).interval;
    const row=await db.$transaction(async tx=>{
      await lock(tx,"worker-attendance",user.id);
      const current=await writeAttendance(tx,user.id,attendanceId);
      const next=action==="start"||action==="resume"?"running":action==="pause"?"paused":"stopped";
      if (next===current.tracking && interval===undefined) return current;
      if ((action==="resume" && current.tracking!=="paused") || (action==="pause" && current.tracking!=="running"))
        return reject(409,"TRACKING_STATE","Status pelacakan tidak sesuai.");
      const now=new Date();
      return tx.attendance.update({where:{id:attendanceId},data:{tracking:next,interval,
        segment:next==="running" && current.tracking!=="running"?{increment:1}:undefined,
        tracked:trackingSeconds(current,now),trackingStart:next==="running"?now:null}});
    });
    res.json({...row,trackingStart:epoch(row.trackingStart)});
  });
  api.post("/attendances/:id/route-points",async (req,res)=>{
    const user=actor(res);
    checkWorker(user);
    const attendanceId=id.parse(req.params.id);
    const {points}=routeInput.parse(req.body);
    const result=await db.$transaction(async tx=>{
      await lock(tx,"worker-attendance",user.id);
      const current=await writeAttendance(tx,user.id,attendanceId);
      const final={accepted:[] as string[],duplicates:[] as string[],rejected:[] as string[]};
      let previous=await tx.locationLog.findFirst({where:{attendanceId,segment:current.segment},orderBy:{sequence:"desc"}});
      let meters=0;
      for (const point of points) {
        if (await tx.locationLog.findUnique({where:{attendanceId_pointId:{attendanceId,pointId:point.pointId}}})) {
          final.duplicates.push(point.pointId); continue;
        }
        const gap=previous?(point.time-epoch(previous.time))/1000:0;
        const step=previous?distance(previous,point):0;
        if (current.tracking!=="running" || point.segment!==current.segment || point.mock
            || point.time<epoch(current.start)-5000 || point.time>Date.now()+5000
            || previous && (point.sequence<=previous.sequence || gap<=0 || step>Math.max(50,gap*35))) {
          final.rejected.push(point.pointId); continue;
        }
        previous=await tx.locationLog.create({data:{attendanceId,pointId:point.pointId,segment:point.segment,
          sequence:point.sequence,latitude:point.latitude,longitude:point.longitude,accuracy:point.accuracy,time:new Date(point.time)}});
        meters+=step;
        final.accepted.push(point.pointId);
      }
      await tx.attendance.update({where:{id:attendanceId},data:{distance:{increment:meters},points:{increment:final.accepted.length}}});
      return final;
    });
    res.json(result);
  });
  api.get("/attendances/:id/route",async (req,res)=>{
    const row=await readAttendance(res,id.parse(req.params.id));
    const {limit,offset}=pagination.parse(req.query);
    res.json((await db.locationLog.findMany({where:{attendanceId:row.id},skip:offset,take:limit,
      orderBy:[{segment:"asc"},{sequence:"asc"}]})).map(routeRow));
  });

  api.get(["/reports/summary","/admin/dashboard"],async (req,res)=>{
    if (req.path==="/admin/dashboard") checkAdmin(actor(res));
    const {where}=await report(req,res);
    const counts=await db.attendance.groupBy({by:["status"],where,_count:true});
    const workerCount=actor(res).role==="ADMIN"?await db.user.count({where:{role:"WORKER",active:true}}):0;
    res.json({counts,workerCount});
  });
  api.get("/admin/workers",async (req,res)=>{
    checkAdmin(actor(res));
    const {limit,offset}=pagination.parse(req.query);
    res.json(await db.user.findMany({where:{role:"WORKER"},select:{id:true,identifier:true,name:true,active:true},
      orderBy:{id:"asc"},skip:offset,take:limit}));
  });
  api.get("/reports/attendance.csv",async (req,res)=>{
    const {where}=await report(req,res);
    const rows=await db.attendance.findMany({where,orderBy:{id:"desc"},take:10001,
      include:{user:{select:userFields},evidence:{include:{sensors:true}}}});
    if(rows.length>10000) return reject(422,"REPORT_TOO_LARGE","Persempit periode laporan.");
    const output=[["id","worker","location","status","start","end","tracking_source",
      "check_in_gps","check_in_camera","check_in_face","check_in_sensors",
      "check_out_gps","check_out_camera","check_out_face","check_out_sensors"]];
    for (const row of rows) {
      const stages=["CHECK_IN","CHECK_OUT"].flatMap(type=>{
        const entry=row.evidence.find(item=>item.type===type);
        return [entry?.gpsSource??"",entry?.cameraSource??"",entry?.faceSource??"",
          entry?.sensors.map(sensor=>sensor.type+":"+sensor.source+":"+sensor.state).join(" ")??""];
      });
      output.push([String(row.id),row.user.name,row.location,row.status,row.start.toISOString(),row.end?.toISOString()??"",row.source,...stages]);
    }
    res.set("Content-Disposition",'attachment; filename="gatel-presensi.csv"');
    res.type("text/csv").send(output.map(row=>row.map(csvCell).join(",")).join("\r\n")+"\r\n");
  });

  server.use((_req,res)=>{res.status(404).json({error:{code:"NOT_FOUND",message:"Endpoint tidak ditemukan."}});});
  server.use((error:unknown,_req:Request,res:Response,_next:express.NextFunction)=>{
    if (error instanceof Failure) {res.status(error.status).json({error:{code:error.code,message:error.message}});return;}
    if (error instanceof multer.MulterError && error.code==="LIMIT_FILE_SIZE" || (error as {status?:number})?.status===413) {
      res.status(413).json({error:{code:"PAYLOAD_TOO_LARGE",message:"Ukuran unggahan melebihi batas."}});return;
    }
    if (error instanceof z.ZodError || error instanceof multer.MulterError || error instanceof SyntaxError) {
      res.status(400).json({error:{code:"INVALID_REQUEST",message:"Data permintaan tidak valid."}});return;
    }
    const code=(error as {code?:string})?.code;
    if (code==="P2002") {res.status(409).json({error:{code:"CONFLICT",message:"Data sudah digunakan."}});return;}
    if (code==="P2025" || code==="ENOENT" || (error as {status?:number})?.status===404) {
      res.status(404).json({error:{code:"NOT_FOUND",message:"Data tidak ditemukan."}});return;
    }
    console.error("Unhandled API failure:",error instanceof Error?error.name:"unknown",code??"");
    res.status(500).json({error:{code:"SERVER_ERROR",message:"Server tidak dapat menyelesaikan permintaan."}});
  });
  return server;
}
