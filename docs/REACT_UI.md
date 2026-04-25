# REACT_UI.md — React 18 Frontend (REST Polling, No WebSocket)

## Project Setup
```bash
npx create-react-app fraud-ui --template typescript
cd fraud-ui
npm install axios
npm start    # runs on http://localhost:3000
```

---

## Page 1: SendTransaction.tsx — Submit a Payment
```tsx
import { useState } from "react";
import axios from "axios";

const API = "http://localhost:8080/api";

export default function SendTransaction() {
  const [form, setForm] = useState({
    transactionId: crypto.randomUUID(),
    userId: "", amount: "", country: "", timestamp: Date.now()
  });
  const [status, setStatus] = useState("");

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await axios.post(`${API}/transactions`, { ...form, amount: Number(form.amount) });
      setStatus("Sent! Check alerts in a moment.");
      setForm(f => ({ ...f, transactionId: crypto.randomUUID(), timestamp: Date.now() }));
    } catch {
      setStatus("Error — is the backend running?");
    }
  };

  return (
    <form onSubmit={submit}>
      <input placeholder="User ID"  value={form.userId}   onChange={e => setForm({...form, userId: e.target.value})} required />
      <input placeholder="Amount"   value={form.amount}   onChange={e => setForm({...form, amount: e.target.value})} type="number" required />
      <input placeholder="Country (DE/FR)" value={form.country} onChange={e => setForm({...form, country: e.target.value})} maxLength={2} required />
      <button type="submit">Send Transaction</button>
      <p>{status}</p>
    </form>
  );
}
```

---

## Page 2: ViewAlerts.tsx — Manual Refresh Polling
```tsx
import { useState } from "react";
import axios from "axios";

interface Alert { alertId: string; userId: string; ruleTriggered: string; detectedAt: string; }

export default function ViewAlerts() {
  const [alerts, setAlerts] = useState<Alert[]>([]);
  const [loading, setLoading] = useState(false);

  const fetchAlerts = async () => {
    setLoading(true);
    const { data } = await axios.get("http://localhost:8080/api/alerts");
    setAlerts(data);
    setLoading(false);
  };

  return (
    <div>
      <button onClick={fetchAlerts} disabled={loading}>
        {loading ? "Loading..." : "Refresh Alerts"}
      </button>
      <table>
        <thead><tr><th>User</th><th>Rule</th><th>Detected At</th></tr></thead>
        <tbody>
          {alerts.map(a => (
            <tr key={a.alertId} style={{ color: a.ruleTriggered === "VELOCITY" ? "red" : "orange" }}>
              <td>{a.userId}</td><td>{a.ruleTriggered}</td><td>{new Date(a.detectedAt).toLocaleString()}</td>
            </tr>
          ))}
        </tbody>
      </table>
      {alerts.length === 0 && <p>No alerts yet. Send 4+ transactions &gt;100 EUR.</p>}
    </div>
  );
}
```

---

## App.tsx — Wire Both Pages
```tsx
import SendTransaction from "./SendTransaction";
import ViewAlerts from "./ViewAlerts";

export default function App() {
  const [page, setPage] = useState<"send" | "alerts">("send");
  return (
    <div style={{ padding: 24, fontFamily: "monospace" }}>
      <h1>PSD2 Fraud Monitor</h1>
      <button onClick={() => setPage("send")}>Send Transaction</button>{" "}
      <button onClick={() => setPage("alerts")}>View Alerts</button>
      <hr />
      {page === "send" ? <SendTransaction /> : <ViewAlerts />}
    </div>
  );
}
```

---

## CORS on Spring Boot (required for React dev server)
```java
@Configuration
public class CorsConfig implements WebMvcConfigurer {
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins("http://localhost:3000")
                .allowedMethods("GET", "POST");
    }
}
```

---

## Week 3 Test Flow
1. Open `http://localhost:3000` in browser
2. Enter `userId=u1`, send 4 transactions of `150 EUR, DE` within 5 minutes
3. Click **View Alerts** → **Refresh Alerts**
4. You should see `u1 | VELOCITY` in red

No real-time push needed here — manual refresh is enough to understand the pipeline.
Auto-polling (setInterval) can be added later as a personal improvement exercise.
