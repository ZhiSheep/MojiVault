import { webcrypto as crypto } from 'node:crypto'
import { readFileSync, writeFileSync } from 'node:fs'
import assert from 'node:assert/strict'
const { subtle } = crypto
const raw = n => crypto.getRandomValues(new Uint8Array(n))
const b64 = bytes => Buffer.from(bytes).toString('base64')
const decode = str => Buffer.from(str,'base64')
const utf8 = str => new TextEncoder().encode(str)
const path = process.argv[2]
if (process.argv[3] === 'verify') {
  const { key, items } = JSON.parse(readFileSync(path))
  const dek = await subtle.importKey('raw',decode(key),'AES-GCM',false,['decrypt'])
  const output = JSON.parse(readFileSync(path+'.out'))
  for (const [i, row] of output.entries()) {
    const clear = await subtle.decrypt({name:'AES-GCM',iv:decode(row.iv)},dek,decode(row.ct_b64))
    assert.deepEqual(JSON.parse(new TextDecoder().decode(clear)),{...items[i].data,title:'来自 Android'})
    assert.notEqual(row.iv, items[i].iv)
  }
  assert.equal(output.length,3)
  console.log('Android → WebCrypto OK')
} else {
  const password = '  测试🧪  '
  const salt = raw(16), iterations = 130000
  const source = await subtle.importKey('raw',utf8('sleepyqing-vault-v2:'+password),'PBKDF2',false,['deriveKey'])
  const kek = await subtle.deriveKey({name:'PBKDF2',salt,iterations,hash:'SHA-256'},source,{name:'AES-GCM',length:256},false,['encrypt'])
  const key = raw(32)
  const dek = await subtle.importKey('raw',key,'AES-GCM',false,['encrypt'])
  async function seal(k, value) {
    const iv = raw(12)
    return { iv:b64(iv),ct_b64:b64(await subtle.encrypt({name:'AES-GCM',iv},k,value)) }
  }
  const wrap = await seal(kek,key), check = await seal(dek,utf8('SLEEPYQING-VAULT-V2-OK'))
  const meta = {salt:b64(salt),iterations,wrapped_dek_iv:wrap.iv,wrapped_dek_ct:wrap.ct_b64,verifier_iv:check.iv,verifier_ct:check.ct_b64}
  const items = []
  for(const data of [{kind:'text',text:'合成测试'}, {kind:'image',data_b64:b64(raw(128)),mime:'image/png'}, {kind:'login',password_history:[{extra:1}],username:'fixture'}]){
    Object.assign(data,{v:2,title:'网页',unknown:true})
    items.push({data,...await seal(dek,utf8(JSON.stringify(data)))})
  }
  writeFileSync(path,JSON.stringify({password,meta,key:b64(key),items}))
}
