import {mkdtemp,rm,utimes,writeFile,readdir} from "node:fs/promises";
import {tmpdir} from "node:os";
import {join} from "node:path";
import {randomBytes,randomUUID} from "node:crypto";
import {afterAll,beforeAll,describe,expect,test} from "vitest";
import request from "supertest";
import sharp from "sharp";
import {app} from "../src/server.js";
import {connect,type Db} from "../src/db.js";
import {config} from "../src/config.js";
import {digest} from "../src/http.js";
import {sweep} from "../src/evidence.js";
import {hashPassword} from "../src/auth.js";

const url=process.env.TEST_DATABASE_URL;
if(url && !new URL(url).pathname.startsWith("/gatel_test_")) throw new Error("Use a dedicated gatel_test_ database.");
const identifier=()=>randomUUID().replaceAll("-","");
const password="Gatel test fixture password";

describe.skipIf(!url)("PostgreSQL API",()=>{
  let db:Db, media:string, client:ReturnType<typeof request>, image:Buffer;
  let admin:string, worker:string, outsider:string, locationId:number, attendanceId:number;
  const auth=(access:string)=>"Bearer "+access;
  async function login(id:string) {
    return (await client.post("/api/v1/auth/login").send({identifier:id,password}).expect(200)).body;
  }
  async function register() {
    const id=identifier();
    const result=await client.post("/api/v1/auth/register")
      .send({identifier:id,name:"Worker fixture",email:id+"@example.test",password,role:"ADMIN"}).expect(201);
    expect(result.body.role).toBe("worker");
    return id;
  }
  function metadata(sessionId?:number) {
    const now=Date.now();
    return {operationId:randomUUID(),attemptId:randomUUID(),captureId:randomUUID(),sha256:digest(image),
      requestedAt:now-300,capturedAt:now-200,inferenceAt:now-100,faceCount:1,locationId,sessionId,
      gpsSource:"REAL",cameraSource:"REAL",faceSource:"REAL",
      gps:{latitude:-7.28,longitude:112.79,accuracy:5,mock:false,time:now},sensors:[]};
  }
  function submit(input:ReturnType<typeof metadata>,bytes=image) {
    return client.post(input.sessionId?"/api/v1/attendances/"+input.sessionId+"/check-out":"/api/v1/attendances/check-in")
      .set("Authorization",auth(worker)).field("metadata",JSON.stringify(input))
      .attach("photo",bytes,{filename:"fixture.jpg",contentType:"image/jpeg"});
  }
  beforeAll(async()=>{
    media=await mkdtemp(join(tmpdir(),"gatel-media-test-"));
    db=connect(url!);
    client=request(app(db,config({NODE_ENV:"test",DATABASE_URL:url,JWT_SECRET:randomBytes(32).toString("hex"),MEDIA_DIR:media})));
    const adminId=identifier();
    await db.user.create({data:{identifier:adminId,email:adminId+"@example.test",name:"Admin fixture",role:"ADMIN",
      passwordHash:await hashPassword(password)}});
    admin=(await login(adminId)).accessToken;
    worker=(await login(await register())).accessToken;
    outsider=(await login(await register())).accessToken;
    image=await sharp({create:{width:16,height:16,channels:3,background:"white"}}).jpeg().toBuffer();
  },15000);
  afterAll(async()=>{await db?.$disconnect();if(media) await rm(media,{recursive:true,force:true});});
  test("ready, rotate refresh, revoke reused token family",async()=>{
    await client.get("/api/v1/ready").expect(200);
    const session=await login(await register());
    const rotated=await client.post("/api/v1/auth/refresh").send({refreshToken:session.refreshToken}).expect(200);
    await client.post("/api/v1/auth/refresh").send({refreshToken:session.refreshToken}).expect(401);
    await client.get("/api/v1/auth/me").set("Authorization",auth(rotated.body.accessToken)).expect(401);
  },15000);
  test("admin confirms site; worker sees it; idempotency survives concurrent calls",async()=>{
    const site={name:"=Site fixture",address:"Test",latitude:-7.28,longitude:112.79,
      radius:100,arrival:"07:00",departure:"17:00",tolerance:10};
    await client.post("/api/v1/locations").set("Authorization",auth(worker)).send(site).expect(403);
    const created=await client.post("/api/v1/locations").set("Authorization",auth(admin)).send(site).expect(201);
    locationId=created.body.id;
    await client.get("/api/v1/locations/"+locationId).set("Authorization",auth(worker)).expect(404);
    await client.post("/api/v1/locations/"+locationId+"/confirm").set("Authorization",auth(admin)).send(site).expect(200);
    await client.get("/api/v1/locations/"+locationId).set("Authorization",auth(worker)).expect(200);
    const input=metadata();
    await submit({...input,sha256:"0".repeat(64)}).expect(422);
    await submit(input,Buffer.alloc(4*1024*1024+1)).expect(413);
    const responses=await Promise.all([submit(input),submit(input)]);
    expect(responses.map(result=>result.status).sort()).toEqual([200,201]);
    await submit(metadata()).expect(409);
    attendanceId=responses.find(result=>result.status===201)!.body.attendanceId;
    await client.get("/api/v1/operations/"+input.operationId).set("Authorization",auth(worker)).expect(200);
    await submit({...input,captureId:randomUUID()}).expect(409);
  },15000);
  test("activity, route batches, private media, checkout and report",async()=>{
    const attendance="/api/v1/attendances/"+attendanceId;
    const photoAddedAt=Date.now()-100;
    const activity=await client.post("/api/v1/activities").set("Authorization",auth(worker))
      .field("metadata",JSON.stringify({title:"Inspect",category:"Site",description:"Fixture activity",photoAddedAt}))
      .attach("photo",image,{filename:"activity.jpg",contentType:"image/jpeg"}).expect(201);
    expect(activity.body.photoAddedAt).toBe(photoAddedAt);
    const activityImage=activity.body.photo as string;
    await client.delete(attendance).set("Authorization",auth(admin)).expect(409);
    const tracking=await client.post(attendance+"/tracking/start").set("Authorization",auth(worker)).send({}).expect(200);
    const point={pointId:randomUUID(),segment:tracking.body.segment,sequence:1,time:Date.now(),
      mock:false,accuracy:5,latitude:-7.28,longitude:112.79};
    const postRoute=()=>client.post(attendance+"/route-points").set("Authorization",auth(worker)).send({points:[point]});
    expect((await postRoute().expect(200)).body.accepted).toEqual([point.pointId]);
    expect((await postRoute().expect(200)).body.duplicates).toEqual([point.pointId]);
    const first=await client.get(attendance+"/evidence").set("Authorization",auth(admin)).expect(200);
    const imageId=first.body.evidence[0].photoId;
    await client.get("/api/v1/media/"+imageId).set("Authorization",auth(outsider)).expect(404);
    await client.get("/api/v1/media/"+imageId).set("Authorization",auth(admin)).expect(200);
    const orphan=randomUUID()+".jpg",old=new Date(Date.now()-2*86400000);
    await writeFile(join(media,orphan),image);
    await utimes(join(media,orphan),old,old);
    await utimes(join(media,imageId+".jpg"),old,old);
    await sweep(db,media);
    expect(await readdir(media)).not.toContain(orphan);
    expect(await readdir(media)).toContain(imageId+".jpg");
    const checkout=metadata(attendanceId);
    await submit(checkout).expect(201);
    await postRoute().expect(409);
    const detail=await client.get(attendance+"/evidence").set("Authorization",auth(admin)).expect(200);
    expect(detail.body.evidence).toHaveLength(2);
    expect(detail.body.evidence[1].photoId).not.toBe(imageId);
    const report=await client.get("/api/v1/reports/attendance.csv").set("Authorization",auth(admin)).expect(200);
    expect(report.text).toContain("'=Site fixture");
    const owner=(await db.attendance.findUniqueOrThrow({where:{id:attendanceId}})).userId;
    await client.get("/api/v1/reports/attendance").query({workerId:owner}).set("Authorization",auth(worker)).expect(403);
    const filtered=await client.get("/api/v1/reports/attendance").query({workerId:owner,status:"COMPLETED",from:Date.now()-3600000})
      .set("Authorization",auth(admin)).expect(200);
    expect(filtered.body.map((row:{id:number})=>row.id)).toContain(attendanceId);
    await client.delete(attendance).set("Authorization",auth(worker)).expect(403);
    await client.delete(attendance).set("Authorization",auth(admin)).expect(204);
    await client.get(attendance).set("Authorization",auth(admin)).expect(404);
    await client.get("/api/v1/media/"+imageId).set("Authorization",auth(admin)).expect(404);
    await client.get("/api/v1/media/"+activityImage).set("Authorization",auth(admin)).expect(404);
    expect(await readdir(media)).not.toContain(imageId+".jpg");
    expect(await readdir(media)).not.toContain(activityImage+".jpg");
  },15000);
});

