import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import CabinetAccess from './CabinetAccess.jsx'
import Workspace from './Workspace.jsx'

createRoot(document.getElementById('root')).render(<StrictMode><Workspace page="access"><CabinetAccess /></Workspace></StrictMode>)
