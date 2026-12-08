import {mkdir} from "node:fs/promises";
import {config} from "./config.js";
import {connect} from "./db.js";
import {app} from "./server.js";
import {sweep} from "./evidence.js";

const cfg=config();
const db=connect(cfg.DATABASE_URL);
await mkdir(cfg.MEDIA_DIR,{recursive:true});
const server=app(db,cfg).listen(cfg.PORT,cfg.HOST,()=>console.log("GATEL API listening on port "+cfg.PORT));
const cleanup=()=>sweep(db,cfg.MEDIA_DIR).catch(()=>console.error("Media reconciliation failed."));
void cleanup();
const timer=setInterval(cleanup,3600000);
timer.unref();
for (const signal of ["SIGINT","SIGTERM"] as const) process.on(signal,()=>{
  clearInterval(timer);
  server.close(()=>{void db.$disconnect();});
});
