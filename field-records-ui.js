/* Field Records UI — all user text is inserted as text, never interpreted as HTML. */
(function(){
 "use strict";
 const DB=window.HarcomFieldRecords,host=document.getElementById("fieldRecords");
 if(!DB||!host)return;
 const $=id=>document.getElementById(id),el=(tag,cls,text)=>{const n=document.createElement(tag);if(cls)n.className=cls;if(text!==undefined)n.textContent=text;return n;};
 const status=el("p","records-status","Opening your private field records database…");
 const summary=el("p","records-summary","");
 const gearForm=el("form","records-form"),gearName=el("input"),gearQty=el("input"),gearCategory=el("input"),gearCondition=el("select"),gearNotes=el("textarea"),gearSave=el("button","","ADD EQUIPMENT");
 gearName.placeholder="Equipment name";gearName.maxLength=120;gearName.required=true;gearName.setAttribute("aria-label","Equipment name");
 gearQty.placeholder="Quantity";gearQty.value="1";gearQty.maxLength=80;gearQty.setAttribute("aria-label","Quantity");
 gearCategory.placeholder="Category";gearCategory.value="General";gearCategory.maxLength=80;gearCategory.setAttribute("aria-label","Category");
 [["serviceable","Serviceable"],["check","Needs checking"],["repair","Needs repair"],["retired","Retired"]].forEach(([v,t])=>{const o=el("option","",t);o.value=v;gearCondition.appendChild(o);});
 gearNotes.placeholder="Notes (optional)";gearNotes.maxLength=4000;gearNotes.setAttribute("aria-label","Equipment notes");
 gearForm.append(gearName,gearQty,gearCategory,gearCondition,gearNotes,gearSave);
 const gearList=el("div","records-list");
 const bookmarkList=el("div","records-list");
 const tripForm=el("form","records-form"),tripTitle=el("input"),tripLocation=el("input"),tripStart=el("input"),tripEnd=el("input"),tripRoute=el("textarea"),tripCheck=el("input"),tripNotes=el("textarea"),tripSave=el("button","","SAVE TRIP");
 tripTitle.placeholder="Trip title";tripTitle.required=true;tripTitle.maxLength=120;
 tripLocation.placeholder="Area / location";tripLocation.maxLength=160;
 tripStart.type="date";tripStart.required=true;tripEnd.type="date";
 tripRoute.placeholder="Route and intended waypoints";tripRoute.maxLength=4000;
 tripCheck.placeholder="Check-in contact / overdue plan";tripCheck.maxLength=160;
 tripNotes.placeholder="Trip notes";tripNotes.maxLength=4000;
 tripForm.append(tripTitle,tripLocation,tripStart,tripEnd,tripRoute,tripCheck,tripNotes,tripSave);
 const tripList=el("div","records-list");
 const exportBtn=el("button","secondary","EXPORT FIELD RECORDS"),importBtn=el("button","secondary","RESTORE FIELD RECORDS"),file=el("input");file.type="file";file.accept="application/json";file.hidden=true;
 const backupRow=el("div","records-actions");backupRow.append(exportBtn,importBtn,file);
 const section=(title,desc,content)=>{const card=el("section","records-card");card.append(el("h3","",title),el("p","records-help",desc),content);return card;};
 host.append(status,summary,section("Equipment inventory","Track kit, quantities and condition. Records stay in this app on this device.",gearForm),gearList,section("Trip plans","Keep a local route outline, dates and check-in plan. This is not live navigation or emergency monitoring.",tripForm),tripList,section("Saved library references","Keep useful offline articles in one place.",bookmarkList),section("Your records backup","Export or restore this database separately from Tasks, Notes and Mission Log.",backupRow));
 function button(label,fn,cls="secondary"){const b=el("button",cls,label);b.type="button";b.addEventListener("click",fn);return b;}
 async function render(){
  try{
   const [gear,trips,bookmarks,s]=await Promise.all([DB.list("equipment"),DB.list("trips"),DB.list("bookmarks"),DB.stats()]);
   status.textContent="Field records database ready · saved locally";status.dataset.state="success";
   summary.textContent=s.equipment+" equipment records · "+s.trips+" trip plans · "+s.bookmarks+" saved library articles";
   gearList.replaceChildren();if(!gear.length)gearList.append(el("p","records-empty","No equipment recorded yet."));
   gear.forEach(x=>{const row=el("article","records-item"),top=el("div","records-item-top");top.append(el("strong","",x.name),el("span","records-tag",x.condition.toUpperCase()));row.append(top,el("p","",x.category+" · Quantity: "+x.quantity));if(x.notes)row.append(el("p","records-help",x.notes));row.append(button("DELETE",async()=>{if(!confirm("Delete "+x.name+" from the equipment inventory?"))return;await DB.remove("equipment",x.id);render();}));gearList.append(row);});
   bookmarkList.replaceChildren();if(!bookmarks.length)bookmarkList.append(el("p","records-empty","No saved references yet. Open an article in the Library and save it here."));
   bookmarks.forEach(x=>{const row=el("article","records-item");row.append(el("strong","",x.title),el("p","records-help","Saved "+new Date(x.savedAt).toLocaleDateString()));row.append(button("OPEN IN LIBRARY",()=>{const tab=document.querySelector('.tab[data-tab="library"]');if(tab)tab.click();if(window.HarcomKnowledgeUI)window.HarcomKnowledgeUI.openArticle(x.articleId).catch(error=>{status.textContent="Reference unavailable: "+error.message;status.dataset.state="warning";});}));row.append(button("REMOVE",async()=>{await DB.remove("bookmarks",x.articleId);render();}));bookmarkList.append(row);});
   tripList.replaceChildren();if(!trips.length)tripList.append(el("p","records-empty","No trip plans recorded yet."));
   trips.forEach(x=>{const row=el("article","records-item");row.append(el("strong","",x.title),el("p","",x.startDate+" to "+x.endDate+(x.location?" · "+x.location:"")));if(x.route)row.append(el("p","records-help","Route: "+x.route));if(x.checkIn)row.append(el("p","records-help","Check-in: "+x.checkIn));if(x.notes)row.append(el("p","records-help",x.notes));row.append(button("DELETE",async()=>{if(!confirm("Delete trip plan "+x.title+"?"))return;await DB.remove("trips",x.id);render();}));tripList.append(row);});
  }catch(e){status.textContent="Field records unavailable: "+e.message;status.dataset.state="warning";}
 }
 gearForm.addEventListener("submit",async e=>{e.preventDefault();gearSave.disabled=true;try{await DB.saveEquipment({name:gearName.value,quantity:gearQty.value,category:gearCategory.value,condition:gearCondition.value,notes:gearNotes.value});gearForm.reset();gearQty.value="1";gearCategory.value="General";await render();}catch(err){status.textContent="Equipment not saved: "+err.message;status.dataset.state="warning";}finally{gearSave.disabled=false;}});
 tripForm.addEventListener("submit",async e=>{e.preventDefault();tripSave.disabled=true;try{await DB.saveTrip({title:tripTitle.value,location:tripLocation.value,startDate:tripStart.value,endDate:tripEnd.value||tripStart.value,route:tripRoute.value,checkIn:tripCheck.value,notes:tripNotes.value});tripForm.reset();await render();}catch(err){status.textContent="Trip not saved: "+err.message;status.dataset.state="warning";}finally{tripSave.disabled=false;}});
 exportBtn.addEventListener("click",async()=>{try{const data=await DB.exportAll(),blob=new Blob([JSON.stringify(data,null,2)],{type:"application/json"}),url=URL.createObjectURL(blob),a=el("a");a.href=url;a.download="harcom-field-records-"+new Date().toISOString().slice(0,10)+".json";a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);status.textContent="Export prepared. Check your Downloads folder and retain the file safely.";}catch(e){status.textContent="Export failed: "+e.message;status.dataset.state="warning";}});
 importBtn.addEventListener("click",()=>file.click());
 file.addEventListener("change",async()=>{const f=file.files&&file.files[0];if(!f)return;try{if(f.size>5*1024*1024)throw new Error("Backup exceeds the 5 MiB safety limit.");const data=JSON.parse(await f.text());if(!confirm("Restore this backup? It replaces Equipment, Trip Plans and Library Bookmarks in this database only."))return;const counts=await DB.importAll(data);status.textContent="Restore verified: "+counts.equipment+" equipment, "+counts.trips+" trips and "+counts.bookmarks+" bookmarks.";await render();}catch(e){status.textContent="Restore rejected; existing records were not changed. "+e.message;status.dataset.state="warning";}finally{file.value="";}});
 render();
})();
