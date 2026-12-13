package com.heoa.flips;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
/** Central source of truth for OSRS Grand Exchange sale tax and after-tax margins. */
public final class MarketMath {
 private static final BigDecimal GE_TAX_RATE=new BigDecimal("0.02");
 private static final long GE_TAX_CAP=5_000_000L;
 private static final Set<String> TAX_EXEMPT_ITEMS=new HashSet<>(Arrays.asList(
 "old school bond","bronze arrow","bronze dart","iron arrow","iron dart","mind rune","steel arrow","steel dart",
 "bass","bread","cake","cooked chicken","cooked meat","herring","lobster","mackerel","meat pie","pike","salmon","shrimps","tuna",
 "ardougne teleport","camelot teleport","civitas illa fortis teleport","falador teleport","games necklace","kourend castle teleport","lumbridge teleport","ring of dueling","teleport to house","varrock teleport",
 "chisel","gardening trowel","glassblowing pipe","hammer","needle","pestle and mortar","rake","saw","secateurs","seed dibber","shears","spade","watering can"));
 private MarketMath(){}
 public static long calculateTax(long salePrice){return calculateTax(salePrice,null);}
 /** Per-item 2% tax, floored to whole GP, capped at 5m; exempt items pay none. */
 public static long calculateTax(long salePrice,String itemName){
  if(salePrice<50L||isTaxExempt(itemName))return 0L;
  long tax=BigDecimal.valueOf(salePrice).multiply(GE_TAX_RATE).setScale(0,RoundingMode.DOWN).longValueExact();
  return Math.min(tax,GE_TAX_CAP);
 }
 public static boolean isTaxExempt(String itemName){
  if(itemName==null)return false;
  String n=itemName.toLowerCase(Locale.ROOT).trim().replace(" (tablet)","").replace("(tablet)","").replaceAll("\\s+"," ");
  if(n.startsWith("energy potion"))return true;
  if(n.equals("games necklace(8)"))n="games necklace";
  if(n.equals("ring of dueling(8)"))n="ring of dueling";
  return TAX_EXEMPT_ITEMS.contains(n);
 }
 public static long calculateNetProfit(long buyPrice,long sellPrice){return calculateNetProfit(buyPrice,sellPrice,null);}
 public static long calculateNetProfit(long buyPrice,long sellPrice,String itemName){
  if(buyPrice<0L||sellPrice<0L)throw new IllegalArgumentException("Prices cannot be negative.");
  return sellPrice-calculateTax(sellPrice,itemName)-buyPrice;
 }
}
