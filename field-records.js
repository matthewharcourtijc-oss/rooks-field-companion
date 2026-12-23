/* HARCOM Field Records — independent IndexedDB for user-owned field data.
 * Does not read or modify Tasks, Notes, Mission Logs, Readiness or Knowledge Library.
 */
(function(root){
  "use strict";
  const NAME="harcom-field-records", VERSION=1;
  const STORES={equipment:"equipment",trips:"trips",bookmarks:"bookmarks",meta:"meta"};
  const LIMITS={title:120,text:4000,quantity:80,records:2000};
  function error(code,message){const e=new Error(message);e.code=code;throw e;}
  function clean(value,max,label,required=true){
    if(typeof value!=="string"||value.length>max||(required&&!value.trim()))error("INVALID_RECORD",label+" is invalid.");
    return value.trim();
  }
  function id(){return root.crypto&&root.crypto.randomUUID?root.crypto.randomUUID():"fr-"+Date.now().toString(36)+"-"+Math.random().toString(36).slice(2,12);}
  function request(req){return new Promise((resolve,reject)=>{req.onsuccess=()=>resolve(req.result);req.onerror=()=>reject(req.error||new Error("Database request failed."));});}
  function done(tx){return new Promise((resolve,reject)=>{tx.oncomplete=resolve;tx.onabort=()=>reject(tx.error||new Error("Database transaction aborted."));tx.onerror=()=>reject(tx.error||new Error("Database transaction failed."));});}
  function transaction(db,stores,mode){if(mode==="readwrite"){try{return db.transaction(stores,mode,{durability:"strict"});}catch(_){return db.transaction(stores,mode);}}return db.transaction(stores,mode);}
  function open(){
    if(!root.indexedDB)return Promise.reject(Object.assign(new Error("IndexedDB is unavailable in this browser."),{code:"UNSUPPORTED"}));
    return new Promise((resolve,reject)=>{
      const req=root.indexedDB.open(NAME,VERSION);
      req.onupgradeneeded=()=>{const db=req.result;
        if(!db.objectStoreNames.contains(STORES.equipment)){const s=db.createObjectStore(STORES.equipment,{keyPath:"id"});s.createIndex("byUpdated","updatedAt");s.createIndex("byName","name");}
        if(!db.objectStoreNames.contains(STORES.trips)){const s=db.createObjectStore(STORES.trips,{keyPath:"id"});s.createIndex("byStart","startDate");s.createIndex("byUpdated","updatedAt");}
        if(!db.objectStoreNames.contains(STORES.bookmarks)){const s=db.createObjectStore(STORES.bookmarks,{keyPath:"articleId"});s.createIndex("bySaved","savedAt");}
        if(!db.objectStoreNames.contains(STORES.meta))db.createObjectStore(STORES.meta,{keyPath:"key"});
      };
      let blocked=false;
      req.onblocked=()=>{blocked=true;reject(Object.assign(new Error("Close other Companion tabs to finish the records database upgrade."),{code:"BLOCKED"}));};
      req.onerror=()=>reject(req.error||new Error("Could not open field records database."));
      req.onsuccess=()=>{const db=req.result;if(blocked){db.close();return;}db.onversionchange=()=>db.close();resolve(db);};
    });
  }
  async function withDb(fn){const db=await open();try{return await fn(db);}finally{db.close();}}
  function validateEquipment(input){
    if(!input||typeof input!=="object")error("INVALID_RECORD","Equipment record is invalid.");
    const name=clean(input.name,LIMITS.title,"Name");
    const quantity=clean(String(input.quantity??"1"),LIMITS.quantity,"Quantity");
    const notes=clean(input.notes||"",LIMITS.text,"Notes",false);
    const condition=["serviceable","check","repair","retired"].includes(input.condition)?input.condition:"check";
    return {id:input.id?clean(input.id,100,"ID"):id(),name,quantity,category:clean(input.category||"General",80,"Category"),condition,notes,createdAt:input.createdAt||new Date().toISOString(),updatedAt:new Date().toISOString()};
  }
  function validateTrip(input){
    if(!input||typeof input!=="object")error("INVALID_RECORD","Trip record is invalid.");
    const startDate=clean(input.startDate||"",30,"Start date");
    if(!/^\d{4}-\d{2}-\d{2}$/.test(startDate)||Number.isNaN(Date.parse(startDate+"T00:00:00Z")))error("INVALID_RECORD","Trip date must use YYYY-MM-DD.");
    const endDate=clean(input.endDate||startDate,30,"End date");
    if(!/^\d{4}-\d{2}-\d{2}$/.test(endDate)||endDate<startDate)error("INVALID_RECORD","Trip end date must be on or after its start date.");
    return {id:input.id?clean(input.id,100,"ID"):id(),title:clean(input.title,LIMITS.title,"Trip title"),location:clean(input.location||"",160,"Location",false),startDate,endDate,route:clean(input.route||"",LIMITS.text,"Route",false),checkIn:clean(input.checkIn||"",160,"Check-in plan",false),notes:clean(input.notes||"",LIMITS.text,"Notes",false),createdAt:input.createdAt||new Date().toISOString(),updatedAt:new Date().toISOString()};
  }
  async function list(store){if(!Object.values(STORES).includes(store)||store==="meta")error("INVALID_STORE","Unknown records collection.");return withDb(async db=>{const tx=db.transaction(store,"readonly"),finished=done(tx),rows=await request(tx.objectStore(store).getAll());await finished;return rows.sort((a,b)=>(b.updatedAt||b.savedAt||"").localeCompare(a.updatedAt||a.savedAt||""));});}
  async function saveEquipment(input){const row=validateEquipment(input);return withDb(async db=>{const tx=transaction(db,STORES.equipment,"readwrite");tx.objectStore(STORES.equipment).put(row);await done(tx);return row;});}
  async function saveTrip(input){const row=validateTrip(input);return withDb(async db=>{const tx=transaction(db,STORES.trips,"readwrite");tx.objectStore(STORES.trips).put(row);await done(tx);return row;});}
  async function remove(store,key){if(![STORES.equipment,STORES.trips,STORES.bookmarks].includes(store))error("INVALID_STORE","Unknown records collection.");return withDb(async db=>{const tx=transaction(db,store,"readwrite");tx.objectStore(store).delete(key);await done(tx);return true;});}
  async function toggleBookmark(articleId,title){
    articleId=clean(articleId,120,"Article ID");title=clean(title,LIMITS.title,"Article title");
    return withDb(async db=>{const tx=transaction(db,STORES.bookmarks,"readwrite"),finished=done(tx),s=tx.objectStore(STORES.bookmarks),req=s.get(articleId);let saved=false;req.onsuccess=()=>{saved=!req.result;if(saved)s.put({articleId,title,savedAt:new Date().toISOString()});else s.delete(articleId);};await finished;return saved;});
  }
  async function exportAll(){
    return withDb(async db=>{const names=[STORES.equipment,STORES.trips,STORES.bookmarks],tx=transaction(db,names,"readonly"),finished=done(tx);
      const [equipment,trips,bookmarks]=await Promise.all(names.map(name=>request(tx.objectStore(name).getAll())));
      await finished;
      const sort=(rows,key)=>rows.sort((a,b)=>(b.updatedAt||b[key]||"").localeCompare(a.updatedAt||a[key]||""));
      return {format:"harcom-field-records",schemaVersion:1,exportedAt:new Date().toISOString(),equipment:sort(equipment,"createdAt"),trips:sort(trips,"startDate"),bookmarks:sort(bookmarks,"savedAt")};
    });
  }
  function validateBackup(input){
    if(!input||input.format!=="harcom-field-records"||input.schemaVersion!==1)error("INVALID_BACKUP","Unsupported field records backup.");
    for(const key of ["equipment","trips","bookmarks"])if(!Array.isArray(input[key])||input[key].length>LIMITS.records)error("INVALID_BACKUP","Backup collection is invalid or too large.");
    if(input.equipment.some(x=>!x||typeof x.id!=="string"||!x.id)||input.trips.some(x=>!x||typeof x.id!=="string"||!x.id))error("INVALID_BACKUP","Every equipment and trip record must have an existing identifier.");
    const equipment=input.equipment.map(validateEquipment),trips=input.trips.map(validateTrip);
    const bookmarks=input.bookmarks.map(b=>({articleId:clean(b.articleId,120,"Article ID"),title:clean(b.title,LIMITS.title,"Article title"),savedAt:typeof b.savedAt==="string"?b.savedAt:new Date().toISOString()}));
    if(new Set(equipment.map(x=>x.id)).size!==equipment.length||new Set(trips.map(x=>x.id)).size!==trips.length||new Set(bookmarks.map(x=>x.articleId)).size!==bookmarks.length)error("INVALID_BACKUP","Backup contains duplicate record identifiers.");
    return {equipment,trips,bookmarks};
  }
  async function importAll(input){
    const data=validateBackup(input);
    return withDb(async db=>{const stores=Object.values(STORES),tx=transaction(db,stores,"readwrite"),p=done(tx);
      for(const name of [STORES.equipment,STORES.trips,STORES.bookmarks])tx.objectStore(name).clear();
      data.equipment.forEach(x=>tx.objectStore(STORES.equipment).put(x));
      data.trips.forEach(x=>tx.objectStore(STORES.trips).put(x));
      data.bookmarks.forEach(x=>tx.objectStore(STORES.bookmarks).put(x));
      await p;return {equipment:data.equipment.length,trips:data.trips.length,bookmarks:data.bookmarks.length};
    });
  }
  async function stats(){const [equipment,trips,bookmarks]=await Promise.all([list(STORES.equipment),list(STORES.trips),list(STORES.bookmarks)]);return {equipment:equipment.length,trips:trips.length,bookmarks:bookmarks.length,database:NAME,version:VERSION};}
  root.HarcomFieldRecords=Object.freeze({list,saveEquipment,saveTrip,remove,toggleBookmark,exportAll,importAll,stats,stores:STORES});
})(window);
