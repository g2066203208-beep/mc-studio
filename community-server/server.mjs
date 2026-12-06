import http from 'node:http';
import {DatabaseSync} from 'node:sqlite';
import {randomBytes,createHash,timingSafeEqual} from 'node:crypto';
import fs from 'node:fs';import path from 'node:path';
const port=Number(process.env.PORT||8787),file=process.env.DB_PATH||'./data/community.sqlite';
fs.mkdirSync(path.dirname(file),{recursive:true});const db=new DatabaseSync(file);
db.exec(`PRAGMA journal_mode=WAL;PRAGMA foreign_keys=ON;
CREATE TABLE IF NOT EXISTS users(id TEXT PRIMARY KEY,token_hash TEXT UNIQUE NOT NULL,name TEXT NOT NULL,created INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS reactions(user_id TEXT REFERENCES users(id),blueprint TEXT,kind TEXT CHECK(kind IN ('like','save','share')),PRIMARY KEY(user_id,blueprint,kind));
CREATE INDEX IF NOT EXISTS reaction_counts ON reactions(blueprint,kind);
CREATE TABLE IF NOT EXISTS messages(id INTEGER PRIMARY KEY AUTOINCREMENT,user_id TEXT REFERENCES users(id),blueprint TEXT,kind TEXT CHECK(kind IN ('comment','chat')),body TEXT NOT NULL,created INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS message_feed ON messages(blueprint,kind,id);
CREATE TABLE IF NOT EXISTS reports(user_id TEXT REFERENCES users(id),message_id INTEGER REFERENCES messages(id) ON DELETE CASCADE,created INTEGER,PRIMARY KEY(user_id,message_id));
CREATE TABLE IF NOT EXISTS rate_limits(key TEXT PRIMARY KEY,window INTEGER,count INTEGER);`);
const allowed=new Set((process.env.ALLOWED_ORIGINS||'https://g2066203208-beep.github.io').split(','));
const ids=new Set((process.env.BLUEPRINT_IDS||'cottage,townhouse,workshop,townscape').split(','));
const hash=s=>createHash('sha256').update(s).digest('hex'), now=()=>Date.now();
const sql=(q,...args)=>db.prepare(q).run(...args),get=(q,...args)=>db.prepare(q).get(...args),all=(q,...args)=>db.prepare(q).all(...args);
class Err extends Error{constructor(status,message){super(message);this.status=status}}
function limit(key,max,ms){const window=Math.floor(now()/ms);const r=get('INSERT INTO rate_limits(key,window,count) VALUES(?,?,1) ON CONFLICT(key) DO UPDATE SET count=CASE WHEN rate_limits.window=excluded.window THEN rate_limits.count+1 ELSE 1 END,window=excluded.window RETURNING count',key,window);if(r.count>max)throw new Err(429,'操作过于频繁');}
function id(v){if(!ids.has(v))throw new Err(404,'蓝图不存在');return v;}
function kind(v){if(!['comment','chat'].includes(v))throw new Err(400,'消息类型错误');return v;}
function auth(req,required=true){const match=(req.headers.authorization||'').match(/^Bearer ([a-f0-9]{64})$/);const user=match&&get('SELECT id,name FROM users WHERE token_hash=?',hash(match[1]));if(!user&&required)throw new Err(401,'请重新连接');return user||null;}
async function body(req){if(!String(req.headers['content-type']).startsWith('application/json'))throw new Err(415,'仅支持 JSON');let size=0,parts=[];for await(const chunk of req){size+=chunk.length;if(size>8192)throw new Err(413,'请求过大');parts.push(chunk);}try{const v=JSON.parse(Buffer.concat(parts));if(!v||typeof v!=='object'||Array.isArray(v))throw Error();return v;}catch{throw new Err(400,'无效请求');}}
function state(b,u){const counts=Object.fromEntries(all('SELECT kind,count(*) AS n FROM reactions WHERE blueprint=? GROUP BY kind',b).map(r=>[r.kind,r.n]));const mine=u?all('SELECT kind FROM reactions WHERE blueprint=? AND user_id=?',b,u.id).map(r=>r.kind):[];return {id:b,likes:counts.like||0,saves:counts.save||0,shares:counts.share||0,comments:get("SELECT count(*) AS n FROM messages WHERE blueprint=? AND kind='comment'",b).n,liked:mine.includes('like'),saved:mine.includes('save')};}
const server=http.createServer(async(req,res)=>{const origin=req.headers.origin;res.setHeader('Vary','Origin');res.setHeader('Cache-Control','no-store');res.setHeader('X-Content-Type-Options','nosniff');res.setHeader('Content-Type','application/json; charset=utf-8');
const send=(status,data)=>{res.statusCode=status;res.end(JSON.stringify(data));};
try{if(origin){if(!allowed.has(origin))throw new Err(403,'不允许的来源');res.setHeader('Access-Control-Allow-Origin',origin);res.setHeader('Access-Control-Allow-Headers','Authorization, Content-Type');res.setHeader('Access-Control-Allow-Methods','GET, POST, PUT, DELETE, OPTIONS');}
if(req.method==='OPTIONS'){res.statusCode=204;return res.end();}
const u=new URL(req.url,'http://localhost'),p=u.pathname,m=req.method;
if(p==='/health'&&m==='GET'){get('SELECT 1');return send(200,{ok:true,service:'blueprint-community'});}
if(p==='/api/session'&&m==='POST'){limit('session:'+hash(req.socket.remoteAddress||'unknown'),60,3600000);const token=randomBytes(32).toString('hex'),uid=randomBytes(12).toString('hex'),name='方块玩家'+uid.slice(0,6);sql('INSERT INTO users VALUES(?,?,?,?)',uid,hash(token),name,now());return send(201,{token,user:{id:uid,name}});}
if(p==='/api/state'&&m==='GET')return send(200,state(id(u.searchParams.get('id')),auth(req,false)));
if(p==='/api/favorites'&&m==='GET'){const user=auth(req);return send(200,{ids:all("SELECT blueprint FROM reactions WHERE user_id=? AND kind='save'",user.id).map(r=>r.blueprint)});}
if(p==='/api/messages'&&m==='GET'){const user=auth(req,false),b=id(u.searchParams.get('id')),k=kind(u.searchParams.get('kind')),after=Number(u.searchParams.get('after')||0);if(!Number.isSafeInteger(after)||after<0)throw new Err(400,'无效游标');const rows=after?all('SELECT m.id,m.body,m.created,m.user_id,u.name FROM messages m JOIN users u ON u.id=m.user_id WHERE blueprint=? AND kind=? AND m.id>? ORDER BY m.id LIMIT 100',b,k,after):all('SELECT m.id,m.body,m.created,m.user_id,u.name FROM messages m JOIN users u ON u.id=m.user_id WHERE blueprint=? AND kind=? ORDER BY m.id DESC LIMIT 100',b,k).reverse();return send(200,{messages:rows.map(r=>({id:r.id,text:r.body,at:r.created,name:r.name,mine:r.user_id===user?.id}))});}
const user=auth(req);limit('write:'+user.id,80,60000);
if(p==='/api/reaction'&&m==='PUT'){const x=await body(req),b=id(x.id);if(!['like','save'].includes(x.kind)||typeof x.active!=='boolean')throw new Err(400,'无效互动');if(x.active)sql('INSERT OR IGNORE INTO reactions VALUES(?,?,?)',user.id,b,x.kind);else sql('DELETE FROM reactions WHERE user_id=? AND blueprint=? AND kind=?',user.id,b,x.kind);return send(200,state(b,user));}
if(p==='/api/share'&&m==='POST'){const x=await body(req),b=id(x.id);sql("INSERT OR IGNORE INTO reactions VALUES(?,?,'share')",user.id,b);return send(200,state(b,user));}
if(p==='/api/messages'&&m==='POST'){const x=await body(req),b=id(x.id),k=kind(x.kind);if(typeof x.text!=='string'||!x.text.trim()||[...x.text].length>500)throw new Err(400,'消息长度应为1–500字');limit('message:'+user.id,12,60000);const r=sql('INSERT INTO messages(user_id,blueprint,kind,body,created) VALUES(?,?,?,?,?)',user.id,b,k,x.text.trim(),now());return send(201,{id:Number(r.lastInsertRowid)});}
const match=p.match(/^\/api\/messages\/(\d+)$/);if(match&&m==='DELETE'){const r=sql('DELETE FROM messages WHERE id=? AND user_id=?',Number(match[1]),user.id);if(!r.changes)throw new Err(404,'消息不存在或无权删除');return send(200,{ok:true});}
if(p==='/api/report'&&m==='POST'){const x=await body(req);if(!Number.isSafeInteger(x.messageId)||!get('SELECT id FROM messages WHERE id=?',x.messageId))throw new Err(404,'消息不存在');sql('INSERT OR IGNORE INTO reports VALUES(?,?,?)',user.id,x.messageId,now());return send(200,{ok:true});}
throw new Err(404,'接口不存在');}catch(e){if(!e.status)console.error(e);if(!res.writableEnded)send(e.status||500,{error:e.status?e.message:'服务器错误'});}});
server.requestTimeout=15000;server.headersTimeout=10000;server.listen(port,'0.0.0.0',()=>console.log('Community server listening',port));process.on('SIGTERM',()=>server.close(()=>{db.close();process.exit(0)}));
