import { createClient } from '@supabase/supabase-js'

const SUPABASE_URL = 'https://zzwaxlawfoepvhnqhqul.supabase.co'
const SUPABASE_KEY = 'sb_publishable_wP3cAYsCCYPvZpJ4p-ys4g_2fg_M7Jn'

export const supabase = createClient(SUPABASE_URL, SUPABASE_KEY, {
  auth: {
    persistSession: true,
    autoRefreshToken: true,
    detectSessionInUrl: true
  }
})
