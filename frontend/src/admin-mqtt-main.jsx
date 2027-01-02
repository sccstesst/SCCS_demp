import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import AdminMqtt from './AdminMqtt.jsx'
import Workspace from './Workspace.jsx'

createRoot(document.getElementById('root')).render(<StrictMode><Workspace page="mqtt"><AdminMqtt /></Workspace></StrictMode>)
