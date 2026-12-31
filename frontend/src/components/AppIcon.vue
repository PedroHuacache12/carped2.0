<script setup lang="ts">
import { ArrowLeftRight, Building2, ChartColumn, ClipboardList, FileText, Hand, Inbox, KeyRound, LayoutGrid, LogOut, MapPin, Menu, Plus, Ban, ChevronLeft, FolderInput, Pencil, ChevronRight, PanelLeftClose, PanelLeftOpen, ScanLine, Search, ShieldCheck, Tag, Users, Wrench, Box } from 'lucide-vue-next'
defineProps<{ name: string; size?: number }>()
const ICONS = { grid: LayoutGrid, scan: ScanLine, tool: Wrench, swap: ArrowLeftRight, hand: Hand, file: FileText, building: Building2, clipboard: ClipboardList, shield: ShieldCheck, chart: ChartColumn, pin: MapPin, users: Users, tag: Tag, key: KeyRound, menu: Menu, edit: Pencil, move: FolderInput, ban: Ban, chevL: ChevronLeft, chevR: ChevronRight, close: PanelLeftClose, open: PanelLeftOpen, logout: LogOut, plus: Plus, search: Search, inbox: Inbox, cube: Box } as const
</script>

<template><component :is="ICONS[name as keyof typeof ICONS] ?? LayoutGrid" :size="size ?? 18" :stroke-width="1.8" /></template>
