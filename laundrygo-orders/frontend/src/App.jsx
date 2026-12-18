import { useEffect, useState } from "react";
import {
  createOrder,
  fetchCustomerReport,
  fetchCustomers,
  fetchHealth,
  fetchOrderDetail,
  fetchOrders,
  fetchServiceTypes,
  markOrderReady,
  pickupOrder,
  rescheduleOrder,
} from "./api/ordersApi";

const INITIAL_FORM = {
  customerId: "1",
  serviceType: "WASH_FOLD",
  weightKg: "3",
  washDate: "2026-12-28",
};

const INITIAL_FILTERS = {
  status: "",
  serviceType: "",
  washDate: "",
};

const STATUS_LABELS = {
  RECEIVED: "Đã nhận đồ",
  READY: "Giặt xong",
  PICKED_UP: "Khách đã lấy",
  CANCELLED: "Đã huỷ",
};

const PAYMENT_LABELS = {
  CASH: "Tiền mặt (CASH)",
  CARD: "Thẻ (CARD)",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

function addDaysIso(isoDate, days) {
  if (!isoDate || !/^\d{4}-\d{2}-\d{2}$/.test(isoDate)) {
    return "";
  }
  const [y, m, d] = isoDate.split("-").map(Number);
  const next = new Date(Date.UTC(y, m - 1, d + days));
  return next.toISOString().slice(0, 10);
}

export default function App() {
  const [today, setToday] = useState("...");
  const [serviceTypes, setServiceTypes] = useState([]);
  const [customers, setCustomers] = useState([]);
  const [orders, setOrders] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState(INITIAL_FILTERS);
  const [banner, setBanner] = useState(null);

  // Active inline action panel: { mode: "reschedule" | "history" | "pickup", order }
  const [activePanel, setActivePanel] = useState(null);
  const [rescheduleDate, setRescheduleDate] = useState("");
  const [historyData, setHistoryData] = useState({ order: null, history: [] });
  const [pickupForm, setPickupForm] = useState({ paymentMethod: "CASH", lostWeightKg: "" });

  // Customer report section
  const [reportDates, setReportDates] = useState({ from: "2026-12-10", to: "2026-12-21" });
  const [reportResult, setReportResult] = useState(null);

  async function refreshList(nextFilters = filters) {
    try {
      const [healthData, ordersData] = await Promise.all([fetchHealth(), fetchOrders(nextFilters)]);
      setToday(healthData.today);
      setOrders(ordersData.orders);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function refreshCustomers() {
    try {
      const customerData = await fetchCustomers();
      setCustomers(customerData.customers);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    Promise.all([fetchServiceTypes(), fetchCustomers()])
      .then(([serviceData, customerData]) => {
        setServiceTypes(serviceData.serviceTypes);
        setCustomers(customerData.customers);
      })
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const payload = { ...form, customerId: Number(form.customerId), weightKg: Number(form.weightKg) };
      const data = await createOrder(payload);
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.order.id}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  function resetFilters() {
    setFilters(INITIAL_FILTERS);
    refreshList(INITIAL_FILTERS);
  }

  async function handleMarkReady(order) {
    try {
      const data = await markOrderReady(order.id);
      setBanner({
        type: "ok",
        text: `Đơn #${data.order.id} đã giặt xong · Hạn lấy đồ: ${data.order.pickupDeadline}`,
      });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openReschedulePanel(order) {
    setRescheduleDate(addDaysIso(order.washDate, 1));
    setActivePanel({ mode: "reschedule", order });
  }

  async function handleRescheduleSubmit(event) {
    event.preventDefault();
    if (!activePanel?.order) return;
    try {
      const data = await rescheduleOrder(activePanel.order.id, rescheduleDate);
      setBanner({
        type: "ok",
        text: `Đã dời lịch đơn #${data.order.id} sang ${data.order.washDate} · Phí lần này: ${money(data.fee)}`,
      });
      setHistoryData({ order: data.order, history: data.history || [] });
      setActivePanel({ mode: "history", order: data.order });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function openHistoryPanel(order) {
    try {
      const detail = await fetchOrderDetail(order.id);
      setHistoryData({ order: detail.order, history: detail.history || [] });
      setActivePanel({ mode: "history", order: detail.order });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openPickupPanel(order) {
    setPickupForm({ paymentMethod: "CASH", lostWeightKg: "" });
    setActivePanel({ mode: "pickup", order });
  }

  async function handlePickupSubmit(event) {
    event.preventDefault();
    if (!activePanel?.order) return;
    try {
      const payload = { paymentMethod: pickupForm.paymentMethod };
      const rawLost = String(pickupForm.lostWeightKg ?? "").trim();
      if (rawLost !== "") {
        if (!/^-?\d+$/.test(rawLost)) {
          setBanner({ type: "err", text: "Số kg thất lạc phải là số nguyên" });
          return;
        }
        const parsedLost = Number(rawLost);
        if (parsedLost !== 0) {
          payload.lostWeightKg = parsedLost;
        }
      }
      const data = await pickupOrder(activePanel.order.id, payload);
      const updated = data.order;
      const lossNote =
        updated.lostWeightKg > 0
          ? ` · Khấu trừ thất lạc ${updated.lostWeightKg} kg: -${money(updated.compensationAmount)}`
          : "";
      setBanner({
        type: "ok",
        text: `Đơn #${updated.id} khách đã lấy (${updated.paymentMethod}) · Phí lưu kho: ${money(updated.storageFee)} · Điểm cộng: +${updated.pointsEarned}${lossNote}`,
      });
      setActivePanel(null);
      await Promise.all([refreshList(), refreshCustomers()]);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleLoadReport(event) {
    event.preventDefault();
    try {
      const data = await fetchCustomerReport(reportDates.from, reportDates.to);
      setReportResult(data);
      setBanner({
        type: "ok",
        text: `Đã tải báo cáo theo khách từ ${data.from} đến ${data.to} (${data.customers.length} khách)`,
      });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  return (
    <div>
      <h1>LaundryGo</h1>
      <div className="meta">Quản lý đơn giặt là · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn giặt</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.customerId} onChange={(e) => setForm({ ...form, customerId: e.target.value })}>
            {customers.map((customer) => (
              <option key={customer.id} value={customer.id}>
                {customer.name} ({customer.points} điểm)
              </option>
            ))}
          </select>
          <select value={form.serviceType} onChange={(e) => setForm({ ...form, serviceType: e.target.value })}>
            {serviceTypes.map((service) => (
              <option key={service.id} value={service.code}>
                {service.name} ({money(service.pricePerKg)}/kg · tối đa {service.dailyCapacityKg}kg/ngày)
              </option>
            ))}
          </select>
          <label>
            Số kg{" "}
            <input
              type="number"
              min="1"
              max="20"
              value={form.weightKg}
              onChange={(e) => setForm({ ...form, weightKg: e.target.value })}
            />
          </label>
          <label>
            Ngày giặt{" "}
            <input
              type="date"
              value={form.washDate}
              onChange={(e) => setForm({ ...form, washDate: e.target.value })}
            />
          </label>
          <span />
          <button type="submit">Tạo đơn</button>
        </form>
      </div>

      <div className="card">
        <h3>Danh sách đơn giặt ({orders.length})</h3>
        <div className="filter-row">
          <select value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>

          <select value={filters.serviceType} onChange={(e) => changeFilter("serviceType", e.target.value)}>
            <option value="">Tất cả dịch vụ</option>
            {serviceTypes.map((service) => (
              <option key={service.id} value={service.code}>
                {service.name}
              </option>
            ))}
          </select>

          <label>
            Ngày giặt{" "}
            <input
              type="date"
              value={filters.washDate}
              onChange={(e) => changeFilter("washDate", e.target.value)}
            />
          </label>

          <button type="button" className="secondary" onClick={resetFilters}>
            Xoá lọc
          </button>
        </div>

        {activePanel?.mode === "reschedule" && (
          <div className="action-panel">
            <h4>
              Dời lịch giặt – Đơn #{activePanel.order.id} ({activePanel.order.customer?.name})
            </h4>
            <p className="panel-note">
              Ngày giặt hiện tại: <strong>{activePanel.order.washDate}</strong> · Đã dời:{" "}
              <strong>{activePanel.order.rescheduleCount}/2 lần</strong> · Tổng phí dời hiện có:{" "}
              <strong>{money(activePanel.order.rescheduleFee)}</strong>
            </p>
            <form className="inline-controls" onSubmit={handleRescheduleSubmit}>
              <label>
                Ngày giặt mới (tối đa +5 ngày){" "}
                <input
                  type="date"
                  value={rescheduleDate}
                  onChange={(e) => setRescheduleDate(e.target.value)}
                  required
                />
              </label>
              <button type="submit">Xác nhận dời lịch</button>
              <button type="button" className="secondary" onClick={() => setActivePanel(null)}>
                Đóng
              </button>
            </form>
          </div>
        )}

        {activePanel?.mode === "history" && (
          <div className="action-panel">
            <div className="panel-header">
              <h4>
                Lịch sử dời lịch – Đơn #{historyData.order?.id} ({historyData.order?.customer?.name})
              </h4>
              <button type="button" className="secondary" onClick={() => setActivePanel(null)}>
                Đóng
              </button>
            </div>
            <p className="panel-note">
              Tổng số lần dời trên đơn: <strong>{historyData.order?.rescheduleCount || 0}</strong> · Tổng phí dời lịch:{" "}
              <strong>{money(historyData.order?.rescheduleFee)}</strong>
            </p>
            {historyData.history.length === 0 ? (
              <div className="empty-note">Chưa có bản ghi lịch sử dời lịch trong MySQL cho đơn này.</div>
            ) : (
              <table className="sub-table">
                <thead>
                  <tr>
                    <th>Lần</th>
                    <th>Ngày giặt trước</th>
                    <th>Ngày giặt sau</th>
                    <th>Số ngày dời</th>
                    <th>Phí lần này</th>
                    <th>Ngày thực hiện</th>
                  </tr>
                </thead>
                <tbody>
                  {historyData.history.map((item, idx) => (
                    <tr key={item.id || idx}>
                      <td>{idx + 1}</td>
                      <td>{item.oldWashDate}</td>
                      <td>{item.newWashDate}</td>
                      <td>+{item.movedDays} ngày</td>
                      <td>{money(item.fee)}</td>
                      <td>{item.rescheduledDate}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        )}

        {activePanel?.mode === "pickup" && (
          <div className="action-panel">
            <h4>
              Khách lấy đồ – Đơn #{activePanel.order.id} ({activePanel.order.customer?.name})
            </h4>
            <p className="panel-note">
              Khối lượng: <strong>{activePanel.order.weightKg} kg</strong> · Tiền giặt:{" "}
              <strong>{money(activePanel.order.washFee)}</strong> · Hạn lấy:{" "}
              <strong>{activePanel.order.pickupDeadline || "—"}</strong>
            </p>
            <form className="inline-controls" onSubmit={handlePickupSubmit}>
              <label>
                Thanh toán{" "}
                <select
                  value={pickupForm.paymentMethod}
                  onChange={(e) => setPickupForm({ ...pickupForm, paymentMethod: e.target.value })}
                >
                  {Object.entries(PAYMENT_LABELS).map(([val, label]) => (
                    <option key={val} value={val}>
                      {label}
                    </option>
                  ))}
                </select>
              </label>
              <label>
                Số kg thất lạc một phần (tuỳ chọn){" "}
                <input
                  type="number"
                  min="0"
                  step="1"
                  placeholder="0 (đủ đồ)"
                  value={pickupForm.lostWeightKg}
                  onChange={(e) => setPickupForm({ ...pickupForm, lostWeightKg: e.target.value })}
                />
              </label>
              <button type="submit">Xác nhận trả đồ</button>
              <button type="button" className="secondary" onClick={() => setActivePanel(null)}>
                Đóng
              </button>
            </form>
          </div>
        )}

        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>ID</th>
                <th>Khách</th>
                <th>Dịch vụ</th>
                <th>Số kg</th>
                <th>Ngày giặt</th>
                <th>Tiền giặt</th>
                <th>Phí dời / Lưu kho</th>
                <th>Hạn lấy / Ngày lấy</th>
                <th>Trạng thái</th>
                <th>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {orders.map((order) => (
                <tr key={order.id}>
                  <td>#{order.id}</td>
                  <td>{order.customer?.name}</td>
                  <td>{order.serviceType?.name}</td>
                  <td>
                    {order.weightKg} kg
                    {order.lostWeightKg > 0 && (
                      <div className="sub-text err-text">Mất {order.lostWeightKg} kg</div>
                    )}
                  </td>
                  <td>{order.washDate}</td>
                  <td>
                    {money(order.washFee)}
                    {order.compensationAmount > 0 && (
                      <div className="sub-text">Đã trừ: -{money(order.compensationAmount)}</div>
                    )}
                  </td>
                  <td>
                    <div className="sub-text">
                      Dời ({order.rescheduleCount}): {money(order.rescheduleFee)}
                    </div>
                    <div className="sub-text">Lưu kho: {money(order.storageFee)}</div>
                  </td>
                  <td>
                    <div>Hạn: {order.pickupDeadline || "—"}</div>
                    {order.pickedUpDate && (
                      <div className="sub-text">
                        Lấy: {order.pickedUpDate} ({order.paymentMethod || "—"} · +{order.pointsEarned}đ)
                      </div>
                    )}
                  </td>
                  <td>
                    <span className={`badge status-${order.status.toLowerCase()}`}>
                      {STATUS_LABELS[order.status] || order.status}
                    </span>
                  </td>
                  <td className="actions-cell">
                    <button
                      type="button"
                      className={order.status === "RECEIVED" ? "btn-sm" : "btn-sm secondary"}
                      onClick={() => handleMarkReady(order)}
                    >
                      Giặt xong
                    </button>
                    <button
                      type="button"
                      className={order.status === "RECEIVED" ? "btn-sm" : "btn-sm secondary"}
                      onClick={() => openReschedulePanel(order)}
                    >
                      Dời lịch
                    </button>
                    <button type="button" className="btn-sm secondary" onClick={() => openHistoryPanel(order)}>
                      Lịch sử
                    </button>
                    <button
                      type="button"
                      className={order.status === "READY" ? "btn-sm" : "btn-sm secondary"}
                      onClick={() => openPickupPanel(order)}
                    >
                      Lấy đồ
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      <div className="card">
        <h3>Báo cáo theo khách (theo ngày lấy đồ)</h3>
        <form className="filter-row" onSubmit={handleLoadReport}>
          <label>
            Từ ngày{" "}
            <input
              type="date"
              value={reportDates.from}
              onChange={(e) => setReportDates({ ...reportDates, from: e.target.value })}
            />
          </label>
          <label>
            Đến ngày{" "}
            <input
              type="date"
              value={reportDates.to}
              onChange={(e) => setReportDates({ ...reportDates, to: e.target.value })}
            />
          </label>
          <button type="submit">Xem báo cáo</button>
        </form>

        {reportResult && (
          <div>
            <div className="panel-note">
              Khoảng ngày lấy đồ: <strong>{reportResult.from}</strong> đến <strong>{reportResult.to}</strong>
            </div>
            {reportResult.customers.length === 0 ? (
              <div className="empty-note">Không có khách hàng nào lấy đồ trong khoảng ngày đã chọn.</div>
            ) : (
              <table>
                <thead>
                  <tr>
                    <th>Mã khách</th>
                    <th>Tên khách</th>
                    <th>Số đơn đã lấy</th>
                    <th>Số đơn lấy trễ</th>
                    <th>Tổng tiền</th>
                  </tr>
                </thead>
                <tbody>
                  {reportResult.customers.map((row) => (
                    <tr key={row.customerId}>
                      <td>#{row.customerId}</td>
                      <td>{row.customerName}</td>
                      <td>{row.pickedUpOrderCount}</td>
                      <td>{row.lateOrderCount}</td>
                      <td>{money(row.totalAmount)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
