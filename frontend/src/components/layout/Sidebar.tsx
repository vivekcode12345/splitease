import * as React from 'react';
import { useAuth } from '../../context/AuthContext';
import { LogOut, Users, Plus, LogIn, X } from 'lucide-react';

interface GroupOption {
    id: number;
    name: string;
    memberCount: number;
    userRole: 'ADMIN' | 'MEMBER';
    inviteCode: string;
}

interface SidebarProps {
    groups: GroupOption[];
    activeGroupId: number | null;
    onSelectGroup: (id: number) => void;
    onCreateGroup: () => void;
    onJoinGroup: () => void;
    onLogout: () => void;
    isOpen: boolean;
    onClose: () => void;
}

const Sidebar: React.FC<SidebarProps> = ({
    groups,
    activeGroupId,
    onSelectGroup,
    onCreateGroup,
    onJoinGroup,
    onLogout,
    isOpen,
    onClose,
}) => {
    const { user } = useAuth();

    return (
        <aside
            id="dashboard-sidebar"
            aria-hidden={!isOpen}
            inert={!isOpen}
            className={`fixed left-0 top-0 z-40 flex h-full w-64 flex-col border-r border-border bg-surface shadow-card transition-transform duration-300 ease-in-out ${
                isOpen ? 'translate-x-0' : '-translate-x-full'
            }`}
        >
            <div className="flex h-16 items-center justify-between border-b border-border px-4">
                <div className="flex items-center gap-2">
                    <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand font-bold text-white">
                        S
                    </div>
                    <span className="text-xl font-bold tracking-tight text-brand">
                        SplitEase
                    </span>
                </div>
                <button
                    type="button"
                    onClick={onClose}
                    aria-label="Close sidebar"
                    className="text-muted transition-colors hover:text-brand md:hidden"
                >
                    <X size={20} />
                </button>
            </div>

            <div className="flex-1 overflow-y-auto p-4 space-y-4">
                <div className="px-2">
                    <h2 className="text-xs font-semibold text-slate-500 uppercase tracking-wider mb-3">
                        Groups
                    </h2>
                    {groups.length === 0 ? (
                        <div className="text-center py-8">
                            <Users className="w-10 h-10 mx-auto text-slate-300 mb-2" />
                            <p className="text-sm text-slate-500">No groups yet</p>
                        </div>
                    ) : (
                        <div className="space-y-2">
                            {groups.map((group) => (
                                <button
                                    key={group.id}
                                    onClick={() => onSelectGroup(group.id)}
                                    className={`flex items-center gap-3 px-3 py-2.5 rounded-lg text-left transition-colors ${
                                        activeGroupId === group.id
                                            ? 'border border-brand bg-brand text-white'
                                            : 'text-muted hover:bg-slate-50 hover:text-brand'
                                    }`}
                                >
                                    <span
                                        aria-hidden="true"
                                        className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-lg text-sm font-semibold ${
                                            activeGroupId === group.id
                                                ? 'bg-white/15 text-white'
                                                : 'bg-slate-100 text-brand'
                                        }`}
                                    >
                                        {group.name.charAt(0).toUpperCase()}
                                    </span>
                                    <div className="flex-1 min-w-0">
                                        <p className="text-sm font-medium truncate">
                                            {group.name}
                                        </p>
                                        <p className={`truncate text-xs ${
                                            activeGroupId === group.id
                                                ? 'text-white/70'
                                                : 'text-muted'
                                        }`}>
                                            {group.memberCount} member{group.memberCount === 1 ? "" : "s"}
                                            • {group.userRole}
                                        </p>
                                    </div>
                                </button>
                            ))}
                        </div>
                    )}
                </div>

                <div className="border-t border-border pt-4">
                    <Button
                        variant="default"
                        onClick={onCreateGroup}
                        className="h-9 w-full rounded-lg text-sm"
                        size="sm"
                    >
                        <Plus size={16} /> Create Group
                    </Button>
                    <Button
                        variant="outline"
                        onClick={onJoinGroup}
                        className="mt-2 h-9 w-full rounded-lg text-sm"
                        size="sm"
                    >
                        <LogIn size={16} /> Join via Invite Code
                    </Button>
                </div>
            </div>

            <div className="border-t border-border p-4">
                {user && (
                    <div className="flex items-center gap-3 px-2">
                        <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-slate-100 text-sm font-semibold text-brand">
                            {user.name.charAt(0).toUpperCase()}
                        </div>
                        <div className="flex-1 min-w-0">
                            <p className="truncate text-sm font-medium text-brand">
                                {user.name}
                            </p>
                            <p className="truncate text-xs text-muted">
                                {user.email}
                            </p>
                        </div>
                        <button
                            type="button"
                            onClick={onLogout}
                            aria-label="Log out"
                            title="Log out"
                            className="flex h-8 w-8 shrink-0 items-center justify-center rounded-md text-muted transition-colors hover:bg-negative-soft hover:text-negative"
                        >
                            <LogOut size={17} />
                        </button>
                    </div>
                )}
            </div>
        </aside>
    );
};

import { Button } from '../ui/Button';

export { Sidebar };