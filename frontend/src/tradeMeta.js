import {
  Car,
  Droplets,
  Hammer,
  KeyRound,
  Paintbrush,
  Sparkles,
  Sprout,
  Wrench,
  Zap,
} from 'lucide-react'

/*
 * One visual identity per trade, shared by the customer quick-picks, the find
 * tabs and any provider trade list. Keys mirror TRADES in constants.js.
 */
export const TRADE_META = {
  PLUMBER: { Icon: Droplets, hint: 'Leaks, geysers, drains' },
  ELECTRICIAN: { Icon: Zap, hint: 'Power, lights, DB boards' },
  CARPENTER: { Icon: Hammer, hint: 'Shelves, doors, repairs' },
  PAINTER: { Icon: Paintbrush, hint: 'Walls, ceilings, trim' },
  MECHANIC: { Icon: Car, hint: 'Servicing and diagnostics' },
  HANDYMAN: { Icon: Wrench, hint: 'Small fixes, odd jobs' },
  CLEANER: { Icon: Sparkles, hint: 'Deep cleans and moves' },
  LOCKSMITH: { Icon: KeyRound, hint: 'Keys, locks, lockouts' },
  GARDENER: { Icon: Sprout, hint: 'Gardens and landscaping' },
}

export const tradeMeta = (value) =>
  TRADE_META[value] ?? { Icon: Wrench, hint: 'Skilled local help' }
