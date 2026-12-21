"use client";

import React, { createContext, useCallback, useContext, useEffect, useState } from "react";
import { cartService } from "@/services";
import type { CartDto } from "@/types";
import { useAuth } from "@/contexts/AuthContext";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage, setGuestCartDirty } from "@/lib/api";

interface CartContextValue {
  cart: CartDto | null;
  loading: boolean;
  refreshCart: () => Promise<void>;
  addToCart: (productId: number, variantId?: number | null, quantity?: number) => Promise<void>;
  updateQuantity: (itemId: number, quantity: number) => Promise<void>;
  removeItem: (itemId: number) => Promise<void>;
  applyCoupon: (code: string) => Promise<void>;
}

const CartContext = createContext<CartContextValue>({
  cart: null,
  loading: false,
  refreshCart: async () => undefined,
  addToCart: async () => undefined,
  updateQuantity: async () => undefined,
  removeItem: async () => undefined,
  applyCoupon: async () => undefined,
});

export function CartProvider({ children }: { children: React.ReactNode }) {
  const { user } = useAuth();
  const { notify } = useToast();
  const [cart, setCart] = useState<CartDto | null>(null);
  const [loading, setLoading] = useState(false);

  const refreshCart = useCallback(async () => {
    if (typeof window === "undefined") return;
    setLoading(true);
    try {
      const data = await cartService.get();
      setCart(data);
    } catch {
      // ignore initial load error when backend offline
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refreshCart();
  }, [refreshCart, user?.id]);

  const addToCart = useCallback(
    async (productId: number, variantId?: number | null, quantity = 1) => {
      try {
        const updated = await cartService.addItem({ productId, variantId, quantity });
        if (!user) {
          setGuestCartDirty(true);
        }
        setCart(updated);
        notify("Added to shopping bag");
      } catch (err) {
        notify(extractErrorMessage(err, "Could not add item to bag"), "error");
        throw err;
      }
    },
    [notify, user]
  );

  const updateQuantity = useCallback(
    async (itemId: number, quantity: number) => {
      try {
        const updated = await cartService.updateItem(itemId, quantity);
        setCart(updated);
      } catch (err) {
        notify(extractErrorMessage(err, "Could not update quantity"), "error");
      }
    },
    [notify]
  );

  const removeItem = useCallback(
    async (itemId: number) => {
      try {
        const updated = await cartService.removeItem(itemId);
        setCart(updated);
        notify("Item removed from bag", "info");
      } catch (err) {
        notify(extractErrorMessage(err, "Could not remove item"), "error");
      }
    },
    [notify]
  );

  const applyCoupon = useCallback(
    async (code: string) => {
      try {
        const updated = await cartService.applyCoupon(code);
        setCart(updated);
        notify(code ? `Coupon ${code.toUpperCase()} applied` : "Coupon removed");
      } catch (err) {
        notify(extractErrorMessage(err, "Invalid coupon code"), "error");
      }
    },
    [notify]
  );

  return (
    <CartContext.Provider
      value={{ cart, loading, refreshCart, addToCart, updateQuantity, removeItem, applyCoupon }}
    >
      {children}
    </CartContext.Provider>
  );
}

export const useCart = () => useContext(CartContext);
