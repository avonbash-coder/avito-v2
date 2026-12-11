import urllib.request, json

SB_URL  = "https://mcdplyjwtozltewealgw.supabase.co"
SB_KEY  = "sb_publishable_AmH5BkG-YDU3aZNAnZPvCg_G07TlT-G"
ZAI_KEY = "5b9c33e6ba9d4e9c81499a9f15f63e93.YRV5uBmn5w79q8F1"

try:
    req = urllib.request.Request(f"{SB_URL}/rest/v1/batches?select=*", headers={"apikey": SB_KEY, "Authorization": f"Bearer {SB_KEY}"})
    print("Supabase:", json.loads(urllib.request.urlopen(req).read().decode()))
except Exception as e:
    print("Supabase ошибка:", e.read().decode() if hasattr(e, "read") else e)

for ep in ["https://api" + ".z.ai/api/paas/v4/chat/completions", "https://open" + ".bigmodel.cn/api/paas/v4/chat/completions"]:
    for model in ["glm-4-flash", "glm-4.5-flash"]:
        try:
            data = json.dumps({"model": model, "messages": [{"role": "user", "content": "Привет"}]}).encode()
            req = urllib.request.Request(ep, data=data, headers={"Authorization": f"Bearer {ZAI_KEY}", "Content-Type": "application/json"})
            res = json.loads(urllib.request.urlopen(req).read().decode())
            print(f"Z.ai ОК ({ep}, {model}):", res["choices"][0]["message"]["content"])
            break
        except Exception as e:
            print(f"Z.ai ({ep}, {model}) ошибка:", e.read().decode() if hasattr(e, "read") else e)
