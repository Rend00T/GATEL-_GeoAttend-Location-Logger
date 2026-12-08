import {config} from "./config.js";
import {connect, lock} from "./db.js";
import {hashPassword, registration} from "./auth.js";

const settings=config();
const db=connect(settings.DATABASE_URL);
try {
  const command=process.argv[2];
  if (command==="admin") {
    const {password,...data}=registration.parse({identifier:process.env.ADMIN_IDENTIFIER,
      name:process.env.ADMIN_NAME,email:process.env.ADMIN_EMAIL,password:process.env.ADMIN_PASSWORD});
    await db.$transaction(async tx=>{
      await lock(tx,"bootstrap",1);
      if (await tx.bootstrap.findUnique({where:{id:1}}) || await tx.user.count({where:{role:"ADMIN"}}))
        throw new Error("Administrator setup is already closed.");
      await tx.user.create({data:{...data,role:"ADMIN",passwordHash:await hashPassword(password)}});
      await tx.bootstrap.create({data:{id:1}});
    });
    console.log("Administrator provisioned.");
  } else if (command==="seed" && settings.NODE_ENV!=="production") {
    const passwordHash=await hashPassword("GatelSyntheticDemo2026");
    for (const role of ["ADMIN","WORKER"] as const) {
      const identifier="demo-"+role.toLowerCase();
      await db.user.upsert({where:{identifier},update:{},
        create:{identifier,name:"GATEL synthetic "+role,email:identifier+"@example.test",role,passwordHash}});
    }
    console.log("Synthetic accounts seeded.");
  } else throw new Error("Unsupported operator command.");
} catch {
  console.error("Operator command failed. Check required input and provisioning status.");
  process.exitCode=1;
} finally {await db.$disconnect();}

