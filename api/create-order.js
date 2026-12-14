const { firebaseAdmin, requireUser, setCors } = require("./_firebase");

module.exports = async function handler(req, res) {
  setCors(req, res);
  if (req.method === "OPTIONS") return res.status(204).end();
  if (req.method !== "POST") return res.status(405).json({ error: "Method not allowed" });
  try {
    const user = await requireUser(req);
    const { db, FieldValue } = firebaseAdmin();
    const { name, mobile, address, items } = req.body || {};
    if (typeof name !== "string" || name.trim().length < 2 || name.trim().length > 80) throw new Error("Valid customer name required.");
    if (typeof mobile !== "string" || !/^[6-9][0-9]{9}$/.test(mobile)) throw new Error("Valid 10-digit mobile number required.");
    if (typeof address !== "string" || address.trim().length < 8 || address.trim().length > 500) throw new Error("Complete delivery address required.");
    if (!Array.isArray(items) || !items.length || items.length > 20) throw new Error("Cart is empty or too large.");

    const cleanItems = [];
    let total = 0;
    for (const item of items) {
      const productId = String(item.productId || "");
      const quantity = Number(item.quantity || 1);
      if (!productId || !Number.isInteger(quantity) || quantity < 1 || quantity > 10) throw new Error("Invalid cart item.");
      const productSnap = await db.collection("products").doc(productId).get();
      if (!productSnap.exists) throw new Error("A product in your cart is no longer available.");
      const product = productSnap.data();
      const price = Number(product.price);
      if (!Number.isFinite(price) || price < 1) throw new Error("Invalid product price.");
      total += price * quantity;
      cleanItems.push({ productId, name: String(product.name || "Handmade product"), price, quantity });
    }
    if (!Number.isSafeInteger(Math.round(total * 100)) || total <= 0 || total > 1000000) throw new Error("Invalid order total.");

    const keyId = process.env.RAZORPAY_KEY_ID;
    const keySecret = process.env.RAZORPAY_KEY_SECRET;
    if (!keyId || !keySecret) throw new Error("Razorpay keys are not configured on the payment server.");
    const receipt = "gs_" + Date.now().toString(36) + "_" + user.uid.slice(0, 8);
    const auth = Buffer.from(keyId + ":" + keySecret).toString("base64");
    const razorResponse = await fetch("https://api.razorpay.com/v1/orders", {
      method: "POST",
      headers: { Authorization: "Basic " + auth, "Content-Type": "application/json" },
      body: JSON.stringify({ amount: Math.round(total * 100), currency: "INR", receipt, notes: { customerUid: user.uid, store: "GS Handmade" } })
    });
    const razorOrder = await razorResponse.json();
    if (!razorResponse.ok) throw new Error(razorOrder.error?.description || "Razorpay could not create the order.");

    await db.collection("pendingPayments").doc(razorOrder.id).set({
      customerId: user.uid, customerEmail: user.email || "", name: name.trim(), mobile, address: address.trim(),
      items: cleanItems, total, amount: razorOrder.amount, currency: "INR", status: "created", createdAt: FieldValue.serverTimestamp()
    });
    return res.status(200).json({
      keyId, orderId: razorOrder.id, amount: razorOrder.amount, currency: "INR",
      prefill: { name: name.trim(), email: user.email || "", contact: mobile }
    });
  } catch (error) {
    console.error("create-order:", error);
    return res.status(400).json({ error: error.message || "Unable to start payment." });
  }
};
