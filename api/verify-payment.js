const crypto = require("crypto");
const { firebaseAdmin, requireUser, setCors } = require("./_firebase");

module.exports = async function handler(req, res) {
  setCors(req, res);
  if (req.method === "OPTIONS") return res.status(204).end();
  if (req.method !== "POST") return res.status(405).json({ error: "Method not allowed" });
  try {
    const user = await requireUser(req);
    const { db, FieldValue } = firebaseAdmin();
    const { razorpay_order_id, razorpay_payment_id, razorpay_signature } = req.body || {};
    if (![razorpay_order_id, razorpay_payment_id, razorpay_signature].every(x => typeof x === "string" && x.length < 200)) {
      throw new Error("Payment verification details are missing.");
    }
    const pendingRef = db.collection("pendingPayments").doc(razorpay_order_id);
    const pendingSnap = await pendingRef.get();
    if (!pendingSnap.exists) throw new Error("Payment order not found.");
    const pending = pendingSnap.data();
    if (pending.customerId !== user.uid) throw new Error("This payment does not belong to your account.");
    if (pending.status === "paid" && pending.orderId) return res.status(200).json({ success: true, orderId: pending.orderId });

    const secret = process.env.RAZORPAY_KEY_SECRET;
    if (!secret) throw new Error("Payment verification is not configured.");
    const expected = crypto.createHmac("sha256", secret).update(razorpay_order_id + "|" + razorpay_payment_id).digest("hex");
    const a = Buffer.from(expected, "hex"), b = Buffer.from(razorpay_signature, "hex");
    if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) throw new Error("Payment signature is invalid.");

    const keyId = process.env.RAZORPAY_KEY_ID;
    const auth = Buffer.from(keyId + ":" + secret).toString("base64");
    const paymentResponse = await fetch("https://api.razorpay.com/v1/payments/" + encodeURIComponent(razorpay_payment_id), {
      headers: { Authorization: "Basic " + auth }
    });
    const payment = await paymentResponse.json();
    if (!paymentResponse.ok || payment.order_id !== razorpay_order_id || payment.amount !== pending.amount || payment.currency !== "INR" || payment.status !== "captured") {
      throw new Error("Payment is not captured. Please contact GS Handmade support if money was debited.");
    }

    const orderRef = db.collection("orders").doc();
    await db.runTransaction(async tx => {
      const latest = await tx.get(pendingRef);
      if (latest.data()?.status === "paid" && latest.data()?.orderId) return;
      tx.set(orderRef, {
        customerId: pending.customerId, customerEmail: pending.customerEmail, name: pending.name, mobile: pending.mobile,
        address: pending.address, items: pending.items, total: pending.total, paymentMethod: "RAZORPAY",
        paymentStatus: "Paid", razorpayOrderId: razorpay_order_id, razorpayPaymentId: razorpay_payment_id,
        status: "New", createdAt: FieldValue.serverTimestamp()
      });
      tx.update(pendingRef, { status: "paid", orderId: orderRef.id, paymentId: razorpay_payment_id, paidAt: FieldValue.serverTimestamp() });
    });
    const finalPending = await pendingRef.get();
    return res.status(200).json({ success: true, orderId: finalPending.data().orderId });
  } catch (error) {
    console.error("verify-payment:", error);
    return res.status(400).json({ success: false, error: error.message || "Payment verification failed." });
  }
};
