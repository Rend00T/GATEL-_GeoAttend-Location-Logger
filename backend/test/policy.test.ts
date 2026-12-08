import {expect,test} from "vitest";
import {validate,type Submission} from "../src/evidence.js";
import {csvCell} from "../src/presentation.js";
import {config} from "../src/config.js";

const now=Date.UTC(2026,11,8,9);
const evidence={requestedAt:now-300,capturedAt:now-200,inferenceAt:now-100,gpsSource:"REAL",cameraSource:"REAL",
  faceSource:"REAL",gps:{latitude:0,longitude:0,accuracy:5,time:now,mock:false},sensors:[]} as Submission;
const site={latitude:0,longitude:0,radius:100};

test("recalculates conservative distance and rejects stale or simulated evidence",()=>{
  expect(validate(evidence,site,false,now)).toBe(0);
  expect(()=>validate({...evidence,gps:{...evidence.gps,time:now-31000}},site,false,now)).toThrow();
  expect(()=>validate({...evidence,gps:{...evidence.gps,latitude:.001}},site,false,now)).toThrow();
  expect(()=>validate({...evidence,faceSource:"DEMO"},site,false,now)).toThrow();
});
test("quotes CSV and neutralizes spreadsheet formulas",()=>{
  expect(csvCell(" =1+1")).toBe("\"' =1+1\"");
  expect(csvCell('a"b')).toBe('"a""b"');
});
test("rejects production simulation",()=>{
  expect(()=>config({NODE_ENV:"production",DATABASE_URL:"postgresql://example/gatel",
    JWT_SECRET:"x".repeat(32),ALLOW_SIMULATION:"true"})).toThrow();
});
