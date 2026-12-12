import * as React from "react";
import { useAuth } from "../../context/useAuth";
import { groupsApi } from "../../api/groups";
import type { GroupResponse } from "../../types";
import { Sidebar } from "../../components/layout/Sidebar";
import { OverviewTab } from "./OverviewTab";
import { ExpensesTab } from "./ExpensesTab";
import { SettleTab } from "./SettleTab";
import { SettlementsTab } from "./SettlementsTab";
import { MembersTab } from "./MembersTab";
import { ActivityTab } from "./ActivityTab";
import { ProfileTab } from "./ProfileTab";
import { CreateGroupModal } from "../../components/groups/CreateGroupModal";
import { JoinGroupModal } from "../../components/groups/JoinGroupModal";
import { AddExpenseModal } from "../../components/expenses/AddExpenseModal";
import { Button } from "../../components/ui/Button";
import {
  ArrowLeftRight,
  Activity,
  Check,
  Copy,
  History,
  LayoutDashboard,
  PanelLeft,
  Plus,
  ReceiptText,
  Settings,
  Users,
} from "lucide-react";
import { Toast } from "../../components/ui/Toast";

type Tab = "overview" | "expenses" | "settle" | "settlements" | "members" | "activity" | "settings";

const tabs: { id: Tab; label: string; icon: typeof LayoutDashboard }[] = [
  { id: "overview", label: "Overview", icon: LayoutDashboard },
  { id: "expenses", label: "Expenses", icon: ReceiptText },
  { id: "settle", label: "Smart Settle", icon: ArrowLeftRight },
  { id: "settlements", label: "Settlements", icon: History },
  { id: "members", label: "Members", icon: Users },
  { id: "activity", label: "Activity", icon: Activity },
  { id: "settings", label: "Settings", icon: Settings },
];

const Dashboard: React.FC = () => {
  const { logout, user } = useAuth();
  const [groups, setGroups] = React.useState<GroupResponse[]>([]);
  const [activeGroup, setActiveGroup] = React.useState<GroupResponse | null>(
    null,
  );
  const [activeTab, setActiveTab] = React.useState<Tab>("overview");
  const [createGroupOpen, setCreateGroupOpen] = React.useState(false);
  const [joinGroupOpen, setJoinGroupOpen] = React.useState(false);
  const [addExpenseOpen, setAddExpenseOpen] = React.useState(false);
  const [refreshKey, setRefreshKey] = React.useState(0);
  const [inviteCopied, setInviteCopied] = React.useState(false);
  const [isSidebarOpen, setIsSidebarOpen] = React.useState(() =>
    typeof window !== "undefined" &&
    window.matchMedia("(min-width: 768px)").matches,
  );
  const [toast, setToast] = React.useState<{
    message: string;
    type: "error" | "success";
  } | null>(null);
  const [groupsLoaded, setGroupsLoaded] = React.useState(false);
  const loading = !groupsLoaded;

  React.useEffect(() => {
    const desktopQuery = window.matchMedia("(min-width: 768px)");
    const syncSidebarWithViewport = (event: MediaQueryListEvent) => {
      setIsSidebarOpen(event.matches);
    };

    desktopQuery.addEventListener("change", syncSidebarWithViewport);
    return () =>
      desktopQuery.removeEventListener("change", syncSidebarWithViewport);
  }, []);

  React.useEffect(() => {
    let active = true;
    groupsApi.list()
      .then((data) => {
        if (!active) return;
        setGroups(data);
        setActiveGroup((current) => current ?? data[0] ?? null);
      })
      .catch((err: unknown) => {
        if (active) {
          setToast({
            message: err instanceof Error ? err.message : "Failed to load groups",
            type: "error",
          });
        }
      })
      .finally(() => {
        if (active) setGroupsLoaded(true);
      });
    return () => {
      active = false;
    };
  }, []);

  const handleCreateGroup = async (data: {
    name: string;
    description?: string;
  }) => {
    try {
      const newGroup = await groupsApi.create(data);
      setGroups((prev) => [...prev, newGroup]);
      setActiveGroup(newGroup);
      setCreateGroupOpen(false);
      setToast({ message: "Group created successfully!", type: "success" });
    } catch (err: any) {
      setToast({
        message: err.message || "Failed to create group",
        type: "error",
      });
    }
  };

  const handleJoinGroup = async (data: { inviteCode: string }) => {
    try {
      const joinedGroup = await groupsApi.join(data);
      setGroups((prev) => [...prev, joinedGroup]);
      setActiveGroup(joinedGroup);
      setJoinGroupOpen(false);
      setToast({ message: "Joined group successfully!", type: "success" });
    } catch (err: any) {
      setToast({
        message: err.message || "Failed to join group",
        type: "error",
      });
    }
  };

  const copyInviteCode = async (code: string) => {
    try {
      await navigator.clipboard.writeText(code);
      setInviteCopied(true);
      window.setTimeout(() => setInviteCopied(false), 1800);
    } catch (err) {
      setToast({
        message:
          err instanceof Error
            ? err.message
            : "Could not copy the invite code",
        type: "error",
      });
    }
  };

  if (loading || !user) return null;

  return (
    <div className="flex h-screen bg-canvas">
      {isSidebarOpen && (
        <button
          type="button"
          aria-label="Close sidebar"
          onClick={() => setIsSidebarOpen(false)}
          className="fixed inset-0 z-30 bg-slate-900/30 md:hidden"
        />
      )}
      <Sidebar
        groups={groups.map((g) => ({
          id: g.id,
          name: g.name,
          memberCount: g.memberCount,
          userRole: g.userRole,
          inviteCode: g.inviteCode,
        }))}
        activeGroupId={activeGroup?.id || null}
        onSelectGroup={(id) => {
          const group = groups.find((g) => g.id === id);
          setActiveGroup(group || null);
          setActiveTab("overview");
          setIsSidebarOpen(false);
        }}
        onCreateGroup={() => setCreateGroupOpen(true)}
        onJoinGroup={() => setJoinGroupOpen(true)}
        onLogout={() => logout()}
        isOpen={isSidebarOpen}
        onClose={() => setIsSidebarOpen(false)}
      />

      <div
        className={`relative z-20 flex flex-1 flex-col overflow-hidden transition-[margin] duration-300 ease-in-out ${
          isSidebarOpen ? "md:ml-64" : "md:ml-0"
        }`}
      >
        <header className="z-20 shrink-0 border-b border-border bg-surface">
          <div className="flex h-16 items-center justify-between gap-4 px-4 md:px-6">
            <div className="flex min-w-0 items-center gap-3">
              <button
                type="button"
                onClick={() => setIsSidebarOpen((open) => !open)}
                aria-controls="dashboard-sidebar"
                aria-label={isSidebarOpen ? "Collapse sidebar" : "Expand sidebar"}
                aria-expanded={isSidebarOpen}
                title={isSidebarOpen ? "Collapse sidebar" : "Expand sidebar"}
                className="flex h-9 w-9 items-center justify-center rounded-md text-muted transition-colors hover:bg-slate-100 hover:text-brand"
              >
                <PanelLeft size={18} />
              </button>
              <span aria-hidden="true" className="h-5 w-px shrink-0 bg-border" />
              <h1 className="truncate text-lg font-semibold tracking-tight text-brand">
                {activeGroup?.name || "Select a group"}
              </h1>
              {activeGroup && (
                <div className="hidden shrink-0 items-center gap-2 sm:flex">
                  <span className="rounded-md bg-slate-100 px-2 py-0.5 text-[11px] font-semibold uppercase tracking-wider text-slate-600">
                    {activeGroup.userRole}
                  </span>
                  <button
                    type="button"
                    onClick={() => copyInviteCode(activeGroup.inviteCode)}
                    aria-label={
                      inviteCopied ? "Invite code copied" : "Copy invite code"
                    }
                    title={inviteCopied ? "Copied!" : "Copy invite code"}
                    className="inline-flex items-center gap-2 rounded-md border border-border bg-canvas px-2.5 py-1 font-mono text-xs text-brand transition-colors hover:border-slate-300"
                  >
                    {inviteCopied ? (
                      <Check size={13} className="text-positive" />
                    ) : (
                      <Copy size={13} />
                    )}
                    {activeGroup.inviteCode}
                    {inviteCopied && (
                      <span className="font-sans text-positive">Copied!</span>
                    )}
                  </button>
                </div>
              )}
            </div>
            {activeGroup && (
              <div className="flex shrink-0 items-center gap-2">
                <Button
                  variant="default"
                  size="sm"
                  className="rounded-lg"
                  onClick={() => setAddExpenseOpen(true)}
                >
                  <Plus size={16} />
                  <span className="hidden sm:inline">Add Expense</span>
                  <span className="sm:hidden">Add</span>
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  aria-label="Settle up"
                  className="rounded-lg"
                  onClick={() => setActiveTab("settle")}
                >
                  <ArrowLeftRight size={15} />
                  <span className="hidden sm:inline">Settle Up</span>
                </Button>
              </div>
            )}
          </div>
          {activeGroup && (
            <nav
              aria-label="Group navigation"
              className="flex h-12 items-stretch gap-6 overflow-x-auto px-4 md:px-6"
            >
              {tabs.map(({ id, label, icon: Icon }) => (
                <button
                  key={id}
                  type="button"
                  aria-current={activeTab === id ? "page" : undefined}
                  onClick={() => setActiveTab(id)}
                  className={`inline-flex shrink-0 items-center gap-2 border-b-2 px-1 text-sm transition-colors ${
                    activeTab === id
                      ? "border-brand font-semibold text-brand"
                      : "border-transparent font-medium text-muted hover:text-brand"
                  }`}
                >
                  <Icon size={16} />
                  {label}
                </button>
              ))}
            </nav>
          )}
        </header>

        <main className="flex-1 overflow-y-auto bg-canvas p-6">
          {toast && (
            <Toast
              message={toast.message}
              type={toast.type}
              onClose={() => setToast(null)}
            />
          )}
          {!activeGroup ? (
            <div className="flex h-full min-h-64 flex-col items-center justify-center gap-3 rounded-2xl border border-border bg-surface p-8 text-center shadow-card">
              <h2 className="text-xl font-semibold text-brand">
                Select a group to get started
              </h2>
              <p className="text-sm text-muted">
                Create a group to start sharing expenses.
              </p>
              <Button
                variant="default"
                onClick={() => setCreateGroupOpen(true)}
              >
                <Plus size={16} /> Create Group
              </Button>
            </div>
          ) : (
            <>
              <div hidden={activeTab !== "overview"}>
                <OverviewTab
                  groupId={activeGroup.id}
                  currentUserId={user.id}
                  refreshKey={refreshKey}
                />
              </div>
              <div hidden={activeTab !== "expenses"}>
                <ExpensesTab
                  key={activeGroup.id}
                  groupId={activeGroup.id}
                  refreshKey={refreshKey}
                  currentUserId={user.id}
                  userRole={activeGroup.userRole}
                />
              </div>
              <div hidden={activeTab !== "settle"}>
                <SettleTab groupId={activeGroup.id} refreshKey={refreshKey} />
              </div>
              <div hidden={activeTab !== "settlements"}>
                <SettlementsTab key={activeGroup.id} groupId={activeGroup.id} />
              </div>
              <div hidden={activeTab !== "members"}>
                <MembersTab
                  key={activeGroup.id}
                  groupId={activeGroup.id}
                  currentUserId={user.id}
                  userRole={activeGroup.userRole}
                  onLeaveGroup={() => {
                    setGroups((previous) =>
                      previous.filter((group) => group.id !== activeGroup.id),
                    );
                    setActiveGroup(null);
                    setActiveTab("overview");
                    setToast({
                      message: "You left the group.",
                      type: "success",
                    });
                  }}
                />
              </div>
              <div hidden={activeTab !== "activity"}>
                <ActivityTab key={activeGroup.id} groupId={activeGroup.id} />
              </div>
              <div hidden={activeTab !== "settings"}>
                <ProfileTab />
              </div>
            </>
          )}
        </main>
      </div>

      <CreateGroupModal
        isOpen={createGroupOpen}
        onClose={() => setCreateGroupOpen(false)}
        onSuccess={handleCreateGroup}
      />
      <JoinGroupModal
        isOpen={joinGroupOpen}
        onClose={() => setJoinGroupOpen(false)}
        onSuccess={handleJoinGroup}
      />
      {activeGroup && (
        <AddExpenseModal
          isOpen={addExpenseOpen}
          onClose={() => setAddExpenseOpen(false)}
          groupId={activeGroup.id}
          onSuccess={() => {
            setAddExpenseOpen(false);
            setRefreshKey((key) => key + 1);
            setToast({ message: "Expense created successfully!", type: "success" });
          }}
        />
      )}
    </div>
  );
};

export default Dashboard;
