import { initializeApp } from 'firebase/app'
import { getAnalytics, isSupported } from 'firebase/analytics'

const firebaseConfig = {
  apiKey: 'AIzaSyByxglXqkkPosk5iI6dQkK6a-OJrpMStGw',
  authDomain: 'controlepontohc.firebaseapp.com',
  projectId: 'controlepontohc',
  storageBucket: 'controlepontohc.firebasestorage.app',
  messagingSenderId: '995406693389',
  appId: '1:995406693389:web:39bde2a7ef482698fc8144',
  measurementId: 'G-YZY8MP6NSV'
}

export const firebaseApp = initializeApp(firebaseConfig)

// Analytics só é iniciado quando o navegador suporta (evita erro em bloqueadores/ambientes restritos).
void isSupported()
  .then((supported) => {
    if (supported) getAnalytics(firebaseApp)
  })
  .catch(() => {
    // ignora falhas de analytics
  })
